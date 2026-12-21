"""Threaded HTTP API server with CIDR allowlist and constant-time Bearer auth."""

from __future__ import annotations

import hmac
import ipaddress
import json
import logging
import re
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any

from .config_store import RunBusyError
from .engine import BackupEngine, DirectionLockError, ValidationError

logger = logging.getLogger("backup_runner.server")

_RUN_DETAIL_RE = re.compile(r"^/api/v1/runs/([^/]+)$")
_MAX_BODY_BYTES = 1024 * 1024  # 1 MiB


def parse_allowed_networks(
    patterns: tuple[str, ...] | list[str],
) -> list[ipaddress.IPv4Network | ipaddress.IPv6Network]:
    nets: list[ipaddress.IPv4Network | ipaddress.IPv6Network] = []
    for raw in patterns:
        entry = raw.strip()
        if not entry:
            continue
        nets.append(ipaddress.ip_network(entry, strict=False))
    return nets


def is_ip_allowed(
    client_ip: str,
    networks: list[ipaddress.IPv4Network | ipaddress.IPv6Network],
) -> bool:
    try:
        addr = ipaddress.ip_address(client_ip)
    except ValueError:
        return False
    # Unwrap IPv4-mapped IPv6 addresses (e.g. ::ffff:127.0.0.1)
    if isinstance(addr, ipaddress.IPv6Address) and addr.ipv4_mapped is not None:
        addr = addr.ipv4_mapped
    return any(addr in net for net in networks)


class BackupHTTPServer(ThreadingHTTPServer):
    """ThreadingHTTPServer carrying BackupEngine, token, and allowed IP networks."""

    allow_reuse_address = True
    daemon_threads = True

    def __init__(
        self,
        server_address: tuple[str, int],
        engine: BackupEngine,
        *,
        bearer_token: str,
        allowed_ips: tuple[str, ...],
    ) -> None:
        if not bearer_token:
            raise ValueError("RUNNER_TOKEN must not be empty")
        self.engine = engine
        self.bearer_token = bearer_token
        self.allowed_networks = parse_allowed_networks(allowed_ips)
        super().__init__(server_address, BackupRequestHandler)


class BackupRequestHandler(BaseHTTPRequestHandler):
    """JSON REST handler for the backup runner API."""

    protocol_version = "HTTP/1.1"
    server: BackupHTTPServer  # type: ignore[assignment]

    def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
        logger.info("%s - %s", self.client_address[0], format % args)

    def _send_json(self, status: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def _check_access(self) -> bool:
        client_ip = self.client_address[0] if self.client_address else ""
        if not is_ip_allowed(client_ip, self.server.allowed_networks):
            self._send_json(403, {"error": f"Client IP '{client_ip}' is not allowed"})
            return False

        auth_header = self.headers.get("Authorization", "")
        if not auth_header.startswith("Bearer "):
            self._send_json(401, {"error": "Missing or invalid Bearer token"})
            return False
        supplied = auth_header[7:]
        if not hmac.compare_digest(
            supplied.encode("utf-8"), self.server.bearer_token.encode("utf-8")
        ):
            self._send_json(401, {"error": "Invalid Bearer token"})
            return False
        return True

    def _read_json_body(self) -> dict[str, Any]:
        length_raw = self.headers.get("Content-Length", "0")
        try:
            length = int(length_raw)
        except ValueError as exc:
            raise ValidationError("Invalid Content-Length header") from exc
        if length < 0 or length > _MAX_BODY_BYTES:
            raise ValidationError("Request body size out of bounds")
        if length == 0:
            return {}
        raw = self.rfile.read(length)
        try:
            data = json.loads(raw.decode("utf-8"))
        except Exception as exc:
            raise ValidationError(f"Invalid JSON body: {exc}") from exc
        if not isinstance(data, dict):
            raise ValidationError("Request body must be a JSON object")
        return data

    def do_GET(self) -> None:  # noqa: N802
        if not self._check_access():
            return
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path.rstrip("/") or "/"
        qs = urllib.parse.parse_qs(parsed.query)

        try:
            if path == "/api/v1/status":
                self._send_json(200, self.server.engine.get_status())
                return
            if path == "/api/v1/drives":
                self._send_json(200, {"drives": self.server.engine.get_drives()})
                return
            if path == "/api/v1/runs":
                limit_raw = (qs.get("limit") or ["30"])[0]
                try:
                    limit = int(limit_raw)
                except ValueError:
                    raise ValidationError("limit must be an integer")
                self._send_json(200, {"runs": self.server.engine.list_runs(limit=limit)})
                return
            m_run = _RUN_DETAIL_RE.match(path)
            if m_run:
                run_id = urllib.parse.unquote(m_run.group(1))
                run = self.server.engine.get_run(run_id)
                if run is None:
                    self._send_json(404, {"error": f"Run '{run_id}' not found"})
                else:
                    self._send_json(200, run)
                return
            self._send_json(404, {"error": "Not found"})
        except ValidationError as exc:
            self._send_json(400, {"error": str(exc)})
        except Exception as exc:
            logger.exception("GET %s failed", path)
            self._send_json(500, {"error": str(exc)})

    def do_PUT(self) -> None:  # noqa: N802
        if not self._check_access():
            return
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path.rstrip("/") or "/"
        try:
            if path == "/api/v1/config":
                body = self._read_json_body()
                updated = self.server.engine.update_config(body)
                self._send_json(200, updated)
                return
            self._send_json(404, {"error": "Not found"})
        except (ValidationError, DirectionLockError, ValueError) as exc:
            self._send_json(400, {"error": str(exc)})
        except Exception as exc:
            logger.exception("PUT %s failed", path)
            self._send_json(500, {"error": str(exc)})

    def do_POST(self) -> None:  # noqa: N802
        if not self._check_access():
            return
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path.rstrip("/") or "/"
        try:
            if path == "/api/v1/runs":
                body = self._read_json_body()
                run = self.server.engine.start_backup_run(
                    targets=body.get("targets"),  # type: ignore[arg-type]
                    windows_archive_path=body.get("windowsArchivePath"),
                    windows_archive_keep_count=body.get("windowsArchiveKeepCount"),
                    removable_mount_path=body.get("removableMountPath"),
                    removable_subdir=body.get("removableSubdir"),
                    include_ai_memory=body.get("includeAiMemory"),
                    triggered_by=str(body.get("triggeredBy") or "MANUAL"),
                    background=True,
                )
                self._send_json(202, run)
                return

            if path == "/api/v1/refresh-dev":
                body = self._read_json_body()
                confirm = body.get("confirmText")
                if not isinstance(confirm, str):
                    raise ValidationError("confirmText must equal 'REFRESH_DEV'")
                sync_minio = body.get("syncMinio", True)
                if not isinstance(sync_minio, bool):
                    raise ValidationError("syncMinio must be a boolean")
                run = self.server.engine.start_dev_refresh(
                    confirm_text=confirm,
                    sync_minio=sync_minio,
                    triggered_by=str(body.get("triggeredBy") or "MANUAL"),
                    background=True,
                )
                self._send_json(202, run)
                return

            if path == "/api/v1/verify":
                body = self._read_json_body()
                snap_path = body.get("snapshotPath")
                if not isinstance(snap_path, str) or not snap_path.strip():
                    raise ValidationError("snapshotPath is required")
                result = self.server.engine.verify(snap_path)
                self._send_json(200, result)
                return

            self._send_json(404, {"error": "Not found"})
        except RunBusyError as exc:
            self._send_json(409, {"error": str(exc)})
        except (ValidationError, DirectionLockError, ValueError) as exc:
            self._send_json(400, {"error": str(exc)})
        except Exception as exc:
            logger.exception("POST %s failed", path)
            self._send_json(500, {"error": str(exc)})


def create_server(engine: BackupEngine) -> BackupHTTPServer:
    """Create a configured BackupHTTPServer from an engine's RunnerEnv."""
    return BackupHTTPServer(
        (engine.env.runner_host, engine.env.runner_port),
        engine,
        bearer_token=engine.env.runner_token,
        allowed_ips=engine.env.runner_allowed_ips,
    )
