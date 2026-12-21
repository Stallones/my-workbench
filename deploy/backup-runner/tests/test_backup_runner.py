"""Comprehensive unit & local-mock tests for the Layered Backup & Sync Runner."""

from __future__ import annotations

import hashlib
import io
import json
import os
import shutil
import subprocess
import sys
import tarfile
import tempfile
import threading
import time
import unittest
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

# Ensure deploy/backup-runner is importable without pip install
_RUNNER_ROOT = Path(__file__).resolve().parents[1]
if str(_RUNNER_ROOT) not in sys.path:
    sys.path.insert(0, str(_RUNNER_ROOT))

from backup_runner.config_store import (  # noqa: E402
    ConfigStore,
    RunBusyError,
    RunnerEnv,
    SingleFlightLock,
    default_backup_config,
)
from backup_runner.drives import (  # noqa: E402
    is_system_drive_path,
    list_drives,
    normalize_windows_or_wsl_path,
    validate_archive_target_path,
    validate_removable_target,
)
from backup_runner.engine import (  # noqa: E402
    AI_CRYPTO_KEY_REMINDER,
    BackupEngine,
    CommandResult,
    DirectionLockError,
    _build_dev_s3_config_json,
    assert_safe_dev_refresh_target,
    assert_safe_minio_target,
    assert_safe_mirror_target,
    assert_safe_pg_target,
    compute_schedule_state,
    evaluate_cross_store_check,
)
from backup_runner.integrity import (  # noqa: E402
    prune_old_snapshots,
    verify_sha256sums,
    verify_snapshot,
    write_sha256sums,
)
from backup_runner.s3_client import S3SigV4Client  # noqa: E402
from backup_runner.server import BackupHTTPServer  # noqa: E402


# ----------------------------------------------------------------------
# Minimal in-memory S3 mock server (supports ListObjectsV2 pagination,
# UTF-8 percent-encoded keys, HEAD/PUT bucket, GET/PUT/DELETE object)
# ----------------------------------------------------------------------


class _MockS3State:
    def __init__(self) -> None:
        self.lock = threading.Lock()
        self.buckets: dict[str, dict[str, bytes]] = {}
        self.last_auth_headers: list[str] = []
        self.last_content_sha256: list[str] = []
        self.page_size = 2  # force pagination in tests


def _start_mock_s3(state: _MockS3State) -> tuple[ThreadingHTTPServer, str]:
    class Handler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
            pass

        def _send(self, status: int, body: bytes = b"", content_type: str = "application/xml") -> None:
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            if self.command != "HEAD":
                self.wfile.write(body)

        def _record_auth(self) -> None:
            with state.lock:
                state.last_auth_headers.append(self.headers.get("Authorization", ""))
                state.last_content_sha256.append(
                    self.headers.get("x-amz-content-sha256", "")
                )

        def _split_path(self) -> tuple[str, str]:
            parsed = urllib.parse.urlparse(self.path)
            raw = parsed.path.lstrip("/")
            if "/" not in raw:
                return urllib.parse.unquote(raw), ""
            b, k = raw.split("/", 1)
            return urllib.parse.unquote(b), urllib.parse.unquote(k)

        def do_HEAD(self) -> None:  # noqa: N802
            self._record_auth()
            bucket, key = self._split_path()
            with state.lock:
                if bucket not in state.buckets:
                    self._send(404)
                elif key and key not in state.buckets[bucket]:
                    self._send(404)
                else:
                    self._send(200)

        def do_PUT(self) -> None:  # noqa: N802
            self._record_auth()
            bucket, key = self._split_path()
            length = int(self.headers.get("Content-Length", "0"))
            data = self.rfile.read(length) if length > 0 else b""
            # Verify payload sha256 header matches actual bytes
            hdr_sha = self.headers.get("x-amz-content-sha256", "")
            actual_sha = hashlib.sha256(data).hexdigest()
            if hdr_sha and hdr_sha != actual_sha:
                self._send(400, b"sha256 mismatch")
                return
            with state.lock:
                if not key:
                    state.buckets.setdefault(bucket, {})
                    self._send(200)
                    return
                if bucket not in state.buckets:
                    self._send(404)
                    return
                state.buckets[bucket][key] = data
            self._send(200)

        def do_GET(self) -> None:  # noqa: N802
            self._record_auth()
            parsed = urllib.parse.urlparse(self.path)
            qs = urllib.parse.parse_qs(parsed.query)
            bucket, key = self._split_path()
            with state.lock:
                if bucket not in state.buckets:
                    self._send(404, b"<Error><Code>NoSuchBucket</Code></Error>")
                    return
                if not key and qs.get("list-type") == ["2"]:
                    prefix = (qs.get("prefix") or [""])[0]
                    keys = sorted(
                        k for k in state.buckets[bucket].keys() if k.startswith(prefix)
                    )
                    token = (qs.get("continuation-token") or ["0"])[0]
                    start = int(token)
                    page = keys[start : start + state.page_size]
                    truncated = start + state.page_size < len(keys)

                    root = ET.Element(
                        "ListBucketResult",
                        {"xmlns": "http://s3.amazonaws.com/doc/2006-03-01/"},
                    )
                    ET.SubElement(root, "Name").text = bucket
                    ET.SubElement(root, "IsTruncated").text = "true" if truncated else "false"
                    if truncated:
                        ET.SubElement(root, "NextContinuationToken").text = str(
                            start + state.page_size
                        )
                    for k in page:
                        val = state.buckets[bucket][k]
                        item = ET.SubElement(root, "Contents")
                        ET.SubElement(item, "Key").text = k
                        ET.SubElement(item, "Size").text = str(len(val))
                        ET.SubElement(item, "ETag").text = f'"{hashlib.md5(val).hexdigest()}"'
                    xml_bytes = ET.tostring(root, encoding="utf-8", xml_declaration=True)
                    self._send(200, xml_bytes, content_type="application/xml")
                    return
                if key not in state.buckets[bucket]:
                    self._send(404, b"<Error><Code>NoSuchKey</Code></Error>")
                    return
                data = state.buckets[bucket][key]
            self._send(200, data, content_type="application/octet-stream")

        def do_DELETE(self) -> None:  # noqa: N802
            self._record_auth()
            bucket, key = self._split_path()
            with state.lock:
                if bucket in state.buckets and key in state.buckets[bucket]:
                    del state.buckets[bucket][key]
                    self._send(204)
                else:
                    self._send(404)

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    port = server.server_address[1]
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    return server, f"http://127.0.0.1:{port}"


class _FakeCommandRunner:
    """In-memory docker/pg_dump/pg_restore/psql/redis stub recording calls."""

    def __init__(
        self,
        *,
        active_file_paths: list[str] | None = None,
        flyway_version: str = "74",
        ai_memory_exists: bool = True,
        mirror_exists: bool = True,
        fail_pg_toc: bool = False,
    ) -> None:
        self.calls: list[list[str]] = []
        self.active_file_paths = active_file_paths if active_file_paths is not None else []
        self.flyway_version = flyway_version
        self.ai_memory_exists = ai_memory_exists
        self.mirror_exists = mirror_exists
        self.fail_pg_toc = fail_pg_toc
        self.updated_configs: list[str] = []

    def run(
        self,
        args: list[str],
        *,
        input_bytes: bytes | None = None,
        stdin_path: Path | None = None,
        stdout_path: Path | None = None,
        timeout: float | None = None,
    ) -> CommandResult:
        self.calls.append(list(args))
        joined = " ".join(args)

        if "pg_dump" in args:
            if stdout_path:
                stdout_path.parent.mkdir(parents=True, exist_ok=True)
                stdout_path.write_bytes(b"PGDMP-FAKE-DUMP-DATA")
            return CommandResult(0)

        if "pg_restore" in args and "--list" in args:
            if self.fail_pg_toc:
                return CommandResult(1, stderr=b"corrupted archive")
            return CommandResult(
                0,
                stdout=b"; Archive created\n1; 1255 16385 TABLE public erp_item\n2; 1255 16386 TABLE public infra_file\n",
            )

        if "pg_restore" in args:
            return CommandResult(0)

        if "test" in args and "-d" in args:
            return CommandResult(0 if self.ai_memory_exists else 1)

        if "tar" in args and "-cf" in args:
            buf = io.BytesIO()
            with tarfile.open(fileobj=buf, mode="w") as tf:
                data = b"memory note content"
                ti = tarfile.TarInfo("ai-memory/notes.md")
                ti.size = len(data)
                tf.addfile(ti, io.BytesIO(data))
            if stdout_path:
                stdout_path.parent.mkdir(parents=True, exist_ok=True)
                stdout_path.write_bytes(buf.getvalue())
            return CommandResult(0)

        if "redis-cli" in joined:
            return CommandResult(0)

        if "psql" in args:
            sql = args[-1] if "-c" in args else ""
            if "to_regclass('public.flyway_schema_history')" in sql:
                return CommandResult(0, stdout=b"t\n")
            if "SELECT version FROM flyway_schema_history" in sql:
                return CommandResult(0, stdout=f"{self.flyway_version}\n".encode())
            if "pg_stat_user_tables" in sql:
                return CommandResult(0, stdout=b'{"infra_file": 2, "erp_item": 10}\n')
            if "to_regclass('public.infra_file')" in sql:
                return CommandResult(0, stdout=b"t\n")
            if "SELECT DISTINCT path FROM infra_file" in sql:
                return CommandResult(
                    0, stdout=("\n".join(self.active_file_paths) + "\n").encode()
                )
            if "FROM pg_database WHERE datname" in sql:
                return CommandResult(0, stdout=b"1\n" if self.mirror_exists else b"\n")
            if "SELECT id, config FROM infra_file_config" in sql:
                row = '1|{"@class":"cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig","endpoint":"http://127.0.0.1:29000","bucket":"my-workbench"}\n'
                return CommandResult(0, stdout=row.encode())
            if sql.startswith("UPDATE infra_file_config"):
                self.updated_configs.append(sql)
                return CommandResult(0)
            return CommandResult(0, stdout=b"")

        return CommandResult(0)


def _http_json(
    url: str,
    *,
    method: str = "GET",
    token: str | None = None,
    body: dict[str, Any] | None = None,
) -> tuple[int, dict[str, Any]]:
    data = json.dumps(body).encode("utf-8") if body is not None else None
    headers = {"Content-Type": "application/json"}
    if token is not None:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as err:
        return err.code, json.loads(err.read().decode("utf-8"))


# ----------------------------------------------------------------------
# Test cases
# ----------------------------------------------------------------------


class S3SigV4ClientTests(unittest.TestCase):
    def setUp(self) -> None:
        self.state = _MockS3State()
        self.server, self.endpoint = _start_mock_s3(self.state)
        self.client = S3SigV4Client(self.endpoint, "AKTEST", "SKTEST", "us-east-1")

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()

    def test_pagination_and_utf8_chinese_colon_keys(self) -> None:
        bucket = "my-workbench"
        self.assertTrue(self.client.create_bucket_if_missing(bucket))
        self.assertFalse(self.client.create_bucket_if_missing(bucket))
        self.assertTrue(self.client.head_bucket(bucket))

        cn_key = "20261122/附件6：三车间设备安装清单.pdf"
        entries = {
            "a/file1.txt": b"one",
            "b/file2.txt": b"two",
            "c/file3.txt": b"three",
            cn_key: "设备清单内容-UTF8".encode("utf-8"),
            "z/space name (1).bin": b"\x00\x01\x02\x03",
        }
        for k, v in entries.items():
            self.client.put_object_bytes(bucket, k, v)

        # Verify SigV4 auth headers and payload hashes were sent
        self.assertTrue(
            all(h.startswith("AWS4-HMAC-SHA256 ") for h in self.state.last_auth_headers)
        )
        self.assertIn(hashlib.sha256(entries[cn_key]).hexdigest(), self.state.last_content_sha256)

        # list_objects must paginate across page_size=2 and return all 5 objects
        listed = self.client.list_objects(bucket)
        self.assertEqual({o.key for o in listed}, set(entries.keys()))

        # GET exact UTF-8 Chinese/colon key
        self.assertEqual(self.client.get_object_bytes(bucket, cn_key), entries[cn_key])

        # Streaming download to file returns exact size & sha256
        with tempfile.TemporaryDirectory() as td:
            dest = Path(td) / "dl.pdf"
            size, sha = self.client.stream_object_to_file(bucket, cn_key, dest)
            self.assertEqual(size, len(entries[cn_key]))
            self.assertEqual(sha, hashlib.sha256(entries[cn_key]).hexdigest())
            self.assertEqual(dest.read_bytes(), entries[cn_key])

        # Delete object
        self.client.delete_object(bucket, "a/file1.txt")
        self.assertNotIn("a/file1.txt", {o.key for o in self.client.list_objects(bucket)})


class IntegrityAndRetentionTests(unittest.TestCase):
    def test_sha256sums_native_check_and_tamper_detection(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            snap = Path(td) / "20261220-030000"
            (snap / "pg").mkdir(parents=True)
            (snap / "minio").mkdir(parents=True)
            (snap / "pg" / "my_workbench.dump").write_bytes(b"PGDMP1234567890")
            (snap / "minio" / "my-workbench.tar").write_bytes(b"TARDATA-HELLO")
            (snap / "manifest.json").write_text('{"ok": true}', encoding="utf-8")

            digest = write_sha256sums(snap)
            self.assertEqual(len(digest), 64)

            # Internal read-back verification
            res = verify_sha256sums(snap)
            self.assertTrue(res["valid"])
            self.assertEqual(res["checkedFiles"], 3)
            self.assertEqual(res["mismatchedFiles"], [])
            self.assertEqual(res["missingFiles"], [])

            # Native GNU sha256sum -c must exit 0
            if shutil.which("sha256sum"):
                proc = subprocess.run(
                    ["sha256sum", "-c", "SHA256SUMS"],
                    cwd=str(snap),
                    capture_output=True,
                    text=True,
                    check=False,
                )
                self.assertEqual(proc.returncode, 0, msg=proc.stderr + proc.stdout)

            # 1-byte tamper detection
            dump = snap / "pg" / "my_workbench.dump"
            raw = bytearray(dump.read_bytes())
            raw[0] ^= 0xFF
            dump.write_bytes(bytes(raw))
            tampered = verify_sha256sums(snap)
            self.assertFalse(tampered["valid"])
            self.assertEqual(tampered["mismatchedFiles"], ["pg/my_workbench.dump"])

            # Standalone verify_snapshot reports invalid cleanly
            v = verify_snapshot(
                str(snap),
                pg_toc_verifier=lambda _p: (True, 5, "ok"),
                extra_allowed_roots=(td,),
            )
            self.assertFalse(v["valid"])
            self.assertTrue(v["pgTocValid"])
            self.assertEqual(v["pgTocEntries"], 5)

    def test_retention_pruning_preserves_non_timestamp_entries(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            for name in (
                "20261217-030000",
                "20261218-030000",
                "20261219-030000",
                "20261220-030000",
                "manual-keep-forever",
                "20261217-not-a-stamp",
                ".tmp-20261220-040000-active",
            ):
                (root / name).mkdir()
            (root / "notes.txt").write_text("keep me", encoding="utf-8")

            pruned = prune_old_snapshots(root, keep_count=2)
            self.assertEqual(pruned, 2)
            remaining = {p.name for p in root.iterdir()}
            self.assertEqual(
                remaining,
                {
                    "20261219-030000",
                    "20261220-030000",
                    "manual-keep-forever",
                    "20261217-not-a-stamp",
                    ".tmp-20261220-040000-active",
                    "notes.txt",
                },
            )


class PathAndDriveSecurityTests(unittest.TestCase):
    def test_path_normalization_and_traversal_rejection(self) -> None:
        self.assertEqual(
            normalize_windows_or_wsl_path(r"D:\workbench-backups\prod"),
            "/mnt/d/workbench-backups/prod",
        )
        self.assertEqual(
            normalize_windows_or_wsl_path("E:/backups/"),
            "/mnt/e/backups",
        )
        self.assertTrue(is_system_drive_path("/mnt/c/backups"))
        self.assertFalse(is_system_drive_path("/mnt/d/backups"))

        for bad in (
            "",
            "relative/path",
            r"D:\foo\..\bar",
            "/mnt/d/../etc",
            "/etc/passwd",
            "/mnt",
            "/",
            "/mnt/d",
            r"\\server\share\dir",
            "/mnt/d/bad\x00path",
        ):
            with self.assertRaises(ValueError, msg=f"Should reject {bad!r}"):
                validate_archive_target_path(bad)

        self.assertEqual(
            validate_removable_target("/mnt/e", "workbench-cold-backups"),
            "/mnt/e/workbench-cold-backups",
        )
        with self.assertRaises(ValueError):
            validate_removable_target("/mnt/e", "../escape")

        defaults = default_backup_config()
        self.assertEqual(defaults["staleThresholdHours"], 26)
        self.assertEqual(defaults["windowsArchiveKeepCount"], 14)
        self.assertEqual(defaults["removableSubdir"], "workbench-cold-backups")

    def test_list_drives_parses_proc_mounts(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            mounts = Path(td) / "mounts"
            mounts.write_text(
                "\n".join(
                    [
                        "none /mnt/wsl tmpfs rw 0 0",
                        "none /mnt/wslg tmpfs rw 0 0",
                        "D:\\134 /mnt/d 9p rw 0 0",
                        "C:\\134 /mnt/c 9p rw 0 0",
                        "tmpfs /tmp tmpfs rw 0 0",
                    ]
                )
                + "\n",
                encoding="utf-8",
            )
            drives = list_drives(str(mounts))
            self.assertEqual([d["letter"] for d in drives], ["C", "D"])
            self.assertTrue(drives[0]["systemDrive"])
            self.assertFalse(drives[1]["systemDrive"])
            self.assertEqual(drives[1]["windowsPath"], "D:\\")


class DirectionLockTests(unittest.TestCase):
    def _env(self, state_dir: Path) -> RunnerEnv:
        return RunnerEnv(state_dir=state_dir, runner_token="secret-tok")

    def test_blocks_prod_containers_and_source_endpoint(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            env = self._env(Path(td))
            with self.assertRaises(DirectionLockError):
                assert_safe_pg_target("prod-postgres", "my_workbench", "prod-postgres", "my_workbench")
            with self.assertRaises(DirectionLockError):
                assert_safe_pg_target("prod-replica", "other", "prod-postgres", "my_workbench")
            with self.assertRaises(DirectionLockError):
                assert_safe_minio_target("http://127.0.0.1:29000/", "any", "http://127.0.0.1:29000")
            with self.assertRaises(DirectionLockError):
                assert_safe_minio_target("http://127.0.0.1:9000", "any", "http://127.0.0.1:29000", "prod-minio")

            # COMMON_MIRROR must NEVER write to dev db or dev bucket
            with self.assertRaises(DirectionLockError):
                assert_safe_mirror_target(
                    "postgresql", "my-workbench", "minio", "http://127.0.0.1:9000", "my-workbench-prod-mirror", env
                )
            with self.assertRaises(DirectionLockError):
                assert_safe_mirror_target(
                    "postgresql", "my_workbench_prod_mirror", "minio", "http://127.0.0.1:9000", "my-workbench", env
                )
            # Valid mirror target passes
            assert_safe_mirror_target(
                "postgresql", "my_workbench_prod_mirror", "minio", "http://127.0.0.1:9000", "my-workbench-prod-mirror", env
            )
            # Valid dev refresh target passes; mirror db rejected
            assert_safe_dev_refresh_target(
                "postgresql", "my-workbench", "minio", "http://127.0.0.1:9000", "my-workbench", env
            )
            with self.assertRaises(DirectionLockError):
                assert_safe_dev_refresh_target(
                    "postgresql", "my_workbench_prod_mirror", "minio", "http://127.0.0.1:9000", "my-workbench", env
                )


class SchedulerAndCrossStoreTests(unittest.TestCase):
    def test_no_catch_up_and_stale_logic(self) -> None:
        tz = timezone(timedelta(hours=8))
        cfg = default_backup_config()
        cfg.update(
            {
                "scheduleEnabled": True,
                "scheduleFrequency": "DAILY",
                "scheduleTime": "03:00",
                "staleThresholdHours": 36,
            }
        )
        # Inside 2-minute window with no run since 03:00 -> trigger
        now_on_time = datetime(2026, 12, 20, 3, 1, 0, tzinfo=tz)
        last_prev = datetime(2026, 12, 19, 3, 0, 30, tzinfo=tz)
        st = compute_schedule_state(cfg, last_prev, now=now_on_time)
        self.assertTrue(st["shouldTriggerNow"])
        self.assertFalse(st["missedScheduleWindow"])
        self.assertFalse(st["stale"])

        # PC woke up at 09:00 -> NO catch-up, missedScheduleWindow=True
        now_late = datetime(2026, 12, 20, 9, 0, 0, tzinfo=tz)
        st_late = compute_schedule_state(cfg, last_prev, now=now_late)
        self.assertFalse(st_late["shouldTriggerNow"])
        self.assertTrue(st_late["missedScheduleWindow"])
        self.assertFalse(st_late["stale"])  # 30h <= 36h threshold

        # 40h since last success -> stale=True
        now_stale = datetime(2026, 12, 20, 19, 0, 0, tzinfo=tz)
        st_stale = compute_schedule_state(cfg, last_prev, now=now_stale)
        self.assertTrue(st_stale["stale"])
        self.assertTrue(st_stale["missedScheduleWindow"])
        self.assertFalse(st_stale["shouldTriggerNow"])

        # INTERVAL_HOURS: missed window does not auto catch-up
        cfg_int = dict(cfg)
        cfg_int["scheduleFrequency"] = "INTERVAL_HOURS"
        cfg_int["scheduleIntervalHours"] = 6
        st_int_due = compute_schedule_state(
            cfg_int, last_prev, now=last_prev + timedelta(hours=6, seconds=30)
        )
        self.assertTrue(st_int_due["shouldTriggerNow"])
        st_int_missed = compute_schedule_state(
            cfg_int, last_prev, now=last_prev + timedelta(hours=7)
        )
        self.assertFalse(st_int_missed["shouldTriggerNow"])
        self.assertTrue(st_int_missed["missedScheduleWindow"])

    def test_cross_store_check_pass_and_fail(self) -> None:
        ok = evaluate_cross_store_check(["a.pdf", "b.pdf"], {"a.pdf", "b.pdf", "extra.pdf"})
        self.assertTrue(ok["checked"])
        self.assertTrue(ok["passed"])
        self.assertEqual(ok["extraObjectsCount"], 1)

        bad = evaluate_cross_store_check(["a.pdf", "missing.pdf"], {"a.pdf"})
        self.assertTrue(bad["checked"])
        self.assertFalse(bad["passed"])
        self.assertEqual(bad["missingObjects"], ["missing.pdf"])

    def test_dev_s3_config_json_preserves_jackson_class(self) -> None:
        raw = '{"@class":"cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig","endpoint":"http://127.0.0.1:29000","bucket":"my-workbench"}'
        updated = json.loads(
            _build_dev_s3_config_json(raw, "http://127.0.0.1:9000", "my-workbench", "u", "p")
        )
        self.assertEqual(
            updated["@class"],
            "cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig",
        )
        self.assertEqual(updated["endpoint"], "http://127.0.0.1:9000")
        self.assertEqual(updated["domain"], "http://127.0.0.1:9000/my-workbench")
        self.assertTrue(updated["enablePathStyleAccess"])
        self.assertFalse(updated["enablePublicAccess"])
        self.assertEqual(updated["region"], "us-east-1")


class EngineAndHTTPServerTests(unittest.TestCase):
    def setUp(self) -> None:
        self.td = tempfile.TemporaryDirectory()
        self.root = Path(self.td.name)
        self.state_dir = self.root / "state"
        self.archive_dir = self.root / "archive"
        self.archive_dir.mkdir(parents=True)

        self.prod_s3_state = _MockS3State()
        self.prod_s3_server, self.prod_s3_ep = _start_mock_s3(self.prod_s3_state)
        self.common_s3_state = _MockS3State()
        self.common_s3_server, self.common_s3_ep = _start_mock_s3(self.common_s3_state)

        self.cn_key = "20261122/附件6：三车间设备安装清单.pdf"
        self.prod_s3_state.buckets["my-workbench"] = {
            self.cn_key: "设备安装清单内容".encode("utf-8"),
            "doc/readme.txt": b"hello backup",
        }
        self.common_s3_state.buckets["my-workbench-prod-mirror"] = {"stale/old.txt": b"old"}

        prod_env = self.root / "prod.env"
        prod_env.write_text("MINIO_ROOT_USER=prodak\nMINIO_ROOT_PASSWORD=prodsk\n", encoding="utf-8")
        common_env = self.root / "common.env"
        common_env.write_text("MINIO_ROOT_USER=commak\nMINIO_ROOT_PASSWORD=commsk\n", encoding="utf-8")

        self.env = RunnerEnv(
            state_dir=self.state_dir,
            runner_token="test-bearer-token-123",
            runner_host="127.0.0.1",
            runner_port=0,
            runner_allowed_ips=("127.0.0.1", "::1"),
            prod_minio_endpoint=self.prod_s3_ep,
            prod_infra_env_file=str(prod_env),
            common_minio_endpoint=self.common_s3_ep,
            common_minio_env_file=str(common_env),
            extra_allowed_roots=(str(self.root),),
        )
        self.cmd = _FakeCommandRunner(active_file_paths=[self.cn_key, "doc/readme.txt"])
        self.clock_seconds = 0
        self.base_time = datetime(2026, 12, 20, 3, 0, 0, tzinfo=timezone.utc)
        self.engine = BackupEngine(
            self.env,
            cmd_runner=self.cmd,
            now_fn=self._tick_clock,
            drives_lister=lambda: [
                {
                    "letter": "D",
                    "mountPath": "/mnt/d",
                    "windowsPath": "D:\\",
                    "fsType": "9p",
                    "totalBytes": 1000,
                    "freeBytes": 500,
                    "writable": True,
                    "systemDrive": False,
                    "label": "D:",
                }
            ],
            enable_scheduler=False,
        )
        self.http_server = BackupHTTPServer(
            ("127.0.0.1", 0),
            self.engine,
            bearer_token=self.env.runner_token,
            allowed_ips=self.env.runner_allowed_ips,
        )
        self.base_url = f"http://127.0.0.1:{self.http_server.server_address[1]}"
        self.http_thread = threading.Thread(
            target=self.http_server.serve_forever, daemon=True
        )
        self.http_thread.start()

    def tearDown(self) -> None:
        self.http_server.shutdown()
        self.http_server.server_close()
        self.prod_s3_server.shutdown()
        self.prod_s3_server.server_close()
        self.common_s3_server.shutdown()
        self.common_s3_server.server_close()
        self.td.cleanup()

    def _tick_clock(self) -> datetime:
        self.clock_seconds += 5
        return self.base_time + timedelta(seconds=self.clock_seconds)

    def test_single_flight_flock_rejects_concurrent_acquire(self) -> None:
        lock1 = SingleFlightLock(self.state_dir / "runner.lock")
        lock2 = SingleFlightLock(self.state_dir / "runner.lock")
        lock1.acquire()
        try:
            with self.assertRaises(RunBusyError):
                lock2.acquire()
        finally:
            lock1.release()
        lock2.acquire()
        lock2.release()

    def test_end_to_end_backup_atomic_failure_and_http_contracts(self) -> None:
        # 401 without token
        code, _ = _http_json(f"{self.base_url}/api/v1/status")
        self.assertEqual(code, 401)

        # 403 IP allowlist check via restricted server
        restricted = BackupHTTPServer(
            ("127.0.0.1", 0),
            self.engine,
            bearer_token=self.env.runner_token,
            allowed_ips=("10.255.255.0/24",),
        )
        rt = threading.Thread(target=restricted.serve_forever, daemon=True)
        rt.start()
        try:
            rcode, _ = _http_json(
                f"http://127.0.0.1:{restricted.server_address[1]}/api/v1/status",
                token=self.env.runner_token,
            )
            self.assertEqual(rcode, 403)
        finally:
            restricted.shutdown()
            restricted.server_close()

        # PUT /api/v1/config
        code, cfg = _http_json(
            f"{self.base_url}/api/v1/config",
            method="PUT",
            token=self.env.runner_token,
            body={
                "windowsArchiveEnabled": True,
                "windowsArchivePath": str(self.archive_dir),
                "windowsArchiveKeepCount": 2,
                "commonMirrorEnabled": True,
                "commonMirrorSyncMinio": True,
                "includeAiMemory": True,
            },
        )
        self.assertEqual(code, 200)
        self.assertEqual(cfg["windowsArchiveKeepCount"], 2)

        # POST /api/v1/runs (202)
        code, started = _http_json(
            f"{self.base_url}/api/v1/runs",
            method="POST",
            token=self.env.runner_token,
            body={"targets": ["COMMON_MIRROR", "WINDOWS_ARCHIVE"]},
        )
        self.assertEqual(code, 202)
        self.assertEqual(started["status"], "RUNNING")
        run_id = started["runId"]

        # Poll until complete
        final_run = started
        for _ in range(100):
            _, final_run = _http_json(
                f"{self.base_url}/api/v1/runs/{run_id}",
                token=self.env.runner_token,
            )
            if final_run["status"] != "RUNNING":
                break
            time.sleep(0.05)

        self.assertEqual(final_run["status"], "SUCCESS", msg=final_run.get("errorMessage"))
        self.assertTrue(final_run["crossStoreCheck"]["passed"])
        self.assertIn(AI_CRYPTO_KEY_REMINDER, final_run["recoveryReminders"])
        self.assertEqual(final_run["minioObjectCount"], 2)

        # Confirm prod read-only PGOPTIONS was passed
        self.assertTrue(
            any("PGOPTIONS=-c default_transaction_read_only=on" in c for c in self.cmd.calls)
        )
        # Confirm common mirror bucket synced and stale key deleted
        self.assertEqual(
            set(self.common_s3_state.buckets["my-workbench-prod-mirror"].keys()),
            {self.cn_key, "doc/readme.txt"},
        )

        # Confirm promoted archive has valid SHA256SUMS, manifest, UTF-8 tar member, no leftover .tmp-
        entries = list(self.archive_dir.iterdir())
        self.assertEqual(len(entries), 1)
        snap_dir = entries[0]
        self.assertFalse(snap_dir.name.startswith(".tmp-"))
        self.assertTrue((snap_dir / "SHA256SUMS").is_file())
        self.assertTrue((snap_dir / "manifest.json").is_file())
        self.assertTrue((snap_dir / "ai-memory" / "ai-memory.tar").is_file())

        # Verify endpoint returns valid
        code, vres = _http_json(
            f"{self.base_url}/api/v1/verify",
            method="POST",
            token=self.env.runner_token,
            body={"snapshotPath": str(snap_dir)},
        )
        self.assertEqual(code, 200)
        self.assertTrue(vres["valid"])
        self.assertTrue(vres["pgTocValid"])

        # Simulate mid-write / missing-object cross-store failure -> prior snapshot untouched, no .tmp- left
        self.cmd.active_file_paths.append("missing-in-minio.pdf")
        failed = self.engine.start_backup_run(
            targets=["WINDOWS_ARCHIVE"], background=False
        )
        self.assertEqual(failed["status"], "FAILED")
        self.assertFalse(failed["crossStoreCheck"]["passed"])
        self.assertEqual(failed["crossStoreCheck"]["missingObjects"], ["missing-in-minio.pdf"])
        self.assertEqual([p.name for p in self.archive_dir.iterdir()], [snap_dir.name])

        # Restore active list and test pg_restore TOC failure cleans up .tmp-
        self.cmd.active_file_paths.pop()
        self.cmd.fail_pg_toc = True
        failed2 = self.engine.start_backup_run(
            targets=["WINDOWS_ARCHIVE"], background=False
        )
        self.assertEqual(failed2["status"], "FAILED")
        self.assertIn("pg_restore --list verification failed", failed2["errorMessage"])
        self.assertEqual([p.name for p in self.archive_dir.iterdir()], [snap_dir.name])
        self.cmd.fail_pg_toc = False

        # DEV_REFRESH confirmText validation (400)
        code, _ = _http_json(
            f"{self.base_url}/api/v1/refresh-dev",
            method="POST",
            token=self.env.runner_token,
            body={"confirmText": "WRONG"},
        )
        self.assertEqual(code, 400)

        # DEV_REFRESH valid run (202)
        code, rf = _http_json(
            f"{self.base_url}/api/v1/refresh-dev",
            method="POST",
            token=self.env.runner_token,
            body={"confirmText": "REFRESH_DEV", "syncMinio": True},
        )
        self.assertEqual(code, 202)
        for _ in range(100):
            _, rf = _http_json(
                f"{self.base_url}/api/v1/runs/{rf['runId']}",
                token=self.env.runner_token,
            )
            if rf["status"] != "RUNNING":
                break
            time.sleep(0.05)
        self.assertEqual(rf["status"], "SUCCESS", msg=rf.get("errorMessage"))
        self.assertEqual(
            set(self.common_s3_state.buckets["my-workbench"].keys()),
            {self.cn_key, "doc/readme.txt"},
        )
        self.assertTrue(len(self.cmd.updated_configs) == 1)
        self.assertIn("S3FileClientConfig", self.cmd.updated_configs[0])

        # GET /api/v1/status & /api/v1/drives & /api/v1/runs
        code, status_resp = _http_json(
            f"{self.base_url}/api/v1/status", token=self.env.runner_token
        )
        self.assertEqual(code, 200)
        self.assertTrue(status_resp["runnerOnline"])
        self.assertTrue(status_resp["commonMirrorInfo"]["exists"])
        self.assertEqual(status_resp["commonMirrorInfo"]["minioObjectCount"], 2)

        code, drives_resp = _http_json(
            f"{self.base_url}/api/v1/drives", token=self.env.runner_token
        )
        self.assertEqual(code, 200)
        self.assertEqual(drives_resp["drives"][0]["letter"], "D")

        # GET /api/v1/runs
        code, runs_resp = _http_json(
            f"{self.base_url}/api/v1/runs?limit=10", token=self.env.runner_token
        )
        self.assertEqual(code, 200)
        self.assertGreaterEqual(len(runs_resp["runs"]), 4)

    def test_removable_media_target_via_http(self) -> None:
        rem_mount = self.root / "usb_e"
        rem_mount.mkdir(parents=True)
        code, started = _http_json(
            f"{self.base_url}/api/v1/runs",
            method="POST",
            token=self.env.runner_token,
            body={
                "targets": ["REMOVABLE_MEDIA"],
                "removableMountPath": str(rem_mount),
            },
        )
        self.assertEqual(code, 202)
        self.assertEqual(started["targets"], ["REMOVABLE_MEDIA"])

        final_run = started
        for _ in range(100):
            _, final_run = _http_json(
                f"{self.base_url}/api/v1/runs/{started['runId']}",
                token=self.env.runner_token,
            )
            if final_run["status"] != "RUNNING":
                break
            time.sleep(0.05)

        self.assertEqual(final_run["status"], "SUCCESS", msg=final_run.get("errorMessage"))
        self.assertEqual(final_run["targetResults"][0]["target"], "REMOVABLE_MEDIA")
        cold_root = rem_mount / "workbench-cold-backups"
        self.assertTrue(cold_root.is_dir())
        snaps = list(cold_root.iterdir())
        self.assertEqual(len(snaps), 1)
        self.assertTrue((snaps[0] / "SHA256SUMS").is_file())

    def test_windows_archive_inline_path_without_saved_config(self) -> None:
        inline_dir = self.root / "inline_win_archive"
        inline_dir.mkdir(parents=True)
        # Explicitly keep saved config windowsArchivePath empty.
        self.engine.update_config({"windowsArchiveEnabled": False, "windowsArchivePath": ""})
        code, started = _http_json(
            f"{self.base_url}/api/v1/runs",
            method="POST",
            token=self.env.runner_token,
            body={
                "targets": ["WINDOWS_ARCHIVE"],
                "windowsArchivePath": str(inline_dir),
                "windowsArchiveKeepCount": 5,
            },
        )
        self.assertEqual(code, 202)
        final_run = started
        for _ in range(100):
            _, final_run = _http_json(
                f"{self.base_url}/api/v1/runs/{started['runId']}",
                token=self.env.runner_token,
            )
            if final_run["status"] != "RUNNING":
                break
            time.sleep(0.05)

        self.assertEqual(final_run["status"], "SUCCESS", msg=final_run.get("errorMessage"))
        self.assertEqual(final_run["targetResults"][0]["target"], "WINDOWS_ARCHIVE")
        snaps = list(inline_dir.iterdir())
        self.assertEqual(len(snaps), 1)
        self.assertTrue((snaps[0] / "SHA256SUMS").is_file())

    def test_http_409_when_single_flight_lock_busy(self) -> None:
        self.engine.lock.acquire()
        try:
            code, err = _http_json(
                f"{self.base_url}/api/v1/runs",
                method="POST",
                token=self.env.runner_token,
                body={"targets": ["COMMON_MIRROR"]},
            )
            self.assertEqual(code, 409)
            self.assertIn("already running", err["error"])
        finally:
            self.engine.lock.release()


if __name__ == "__main__":
    unittest.main()
