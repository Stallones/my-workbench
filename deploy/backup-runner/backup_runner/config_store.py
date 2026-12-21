"""Environment loading, persistent config/run store, and single-flight lock."""

from __future__ import annotations

import copy
import dataclasses
import fcntl
import json
import os
import re
import threading
from pathlib import Path
from typing import Any

MAX_STORED_RUNS = 100
VALID_FREQUENCIES = frozenset({"DAILY", "WEEKLY", "INTERVAL_HOURS"})
_TIME_RE = re.compile(r"^(?:[01]\d|2[0-3]):[0-5]\d$")
_DEFAULT_REPO_ROOT = Path(__file__).resolve().parents[3]


class RunBusyError(RuntimeError):
    """Raised when another backup/refresh operation holds the single-flight lock."""


def parse_env_file(path: str | Path) -> dict[str, str]:
    """Parse a shell-style KEY=VALUE env file without executing it."""
    p = Path(path)
    if not p.is_file():
        return {}
    result: dict[str, str] = {}
    for raw_line in p.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("export "):
            line = line[7:].strip()
        if "=" not in line:
            continue
        key, val = line.split("=", 1)
        key = key.strip()
        val = val.strip()
        if not key:
            continue
        if len(val) >= 2 and val[0] == val[-1] and val[0] in ("'", '"'):
            val = val[1:-1]
        result[key] = val
    return result


@dataclasses.dataclass(frozen=True)
class RunnerEnv:
    """Immutable runtime settings loaded from environment / runner.env."""

    state_dir: Path
    runner_token: str
    runner_host: str = "127.0.0.1"
    runner_port: int = 18990
    runner_allowed_ips: tuple[str, ...] = (
        "127.0.0.1",
        "::1",
        "172.16.0.0/12",
        "192.168.0.0/16",
    )

    prod_pg_container: str = "prod-postgres"
    prod_pg_db: str = "my_workbench"
    prod_minio_endpoint: str = "http://127.0.0.1:29000"
    prod_minio_bucket: str = "my-workbench"
    prod_workbench_container: str = "prod-workbench-backend"
    prod_ai_memory_path: str = "/data/ai-memory"
    prod_infra_env_file: str = "/home/marcus/project/infra-prod/.secrets/infra.env"

    common_pg_container: str = "postgresql"
    common_mirror_db: str = "my_workbench_prod_mirror"
    common_dev_db: str = "my-workbench"
    common_minio_container: str = "minio"
    common_minio_endpoint: str = "http://127.0.0.1:9000"
    common_mirror_bucket: str = "my-workbench-prod-mirror"
    common_dev_bucket: str = "my-workbench"
    common_redis_container: str = "redis"
    common_minio_env_file: str = str(
        _DEFAULT_REPO_ROOT / ".local/common-stack-20261118/minio.env"
    )

    extra_allowed_roots: tuple[str, ...] = ()

    @classmethod
    def from_environ(
        cls,
        environ: dict[str, str] | None = None,
        env_file: str | Path | None = None,
    ) -> "RunnerEnv":
        env = dict(os.environ if environ is None else environ)
        raw_state = env.get("BACKUP_RUNNER_STATE_DIR")
        state_dir = (
            Path(raw_state) if raw_state else _DEFAULT_REPO_ROOT / ".local/backup-runner"
        )
        file_vars: dict[str, str] = {}
        candidate_env = Path(env_file) if env_file else state_dir / "runner.env"
        if candidate_env.is_file():
            file_vars = parse_env_file(candidate_env)

        def get(key: str, default: str = "") -> str:
            return env.get(key, file_vars.get(key, default))

        raw_ips = get(
            "RUNNER_ALLOWED_IPS",
            "127.0.0.1,::1,172.16.0.0/12,192.168.0.0/16",
        )
        allowed_ips = tuple(x.strip() for x in raw_ips.split(",") if x.strip())

        raw_extra = get("BACKUP_RUNNER_EXTRA_ALLOWED_ROOTS", "")
        extra_roots = tuple(
            os.path.realpath(x.strip())
            for x in re.split(r"[,:]", raw_extra)
            if x.strip()
        )

        return cls(
            state_dir=state_dir,
            runner_token=get("RUNNER_TOKEN", ""),
            runner_host=get("RUNNER_HOST", "127.0.0.1"),
            runner_port=int(get("RUNNER_PORT", "18990")),
            runner_allowed_ips=allowed_ips,
            prod_pg_container=get("PROD_PG_CONTAINER", "prod-postgres"),
            prod_pg_db=get("PROD_PG_DB", "my_workbench"),
            prod_minio_endpoint=get("PROD_MINIO_ENDPOINT", "http://127.0.0.1:29000"),
            prod_minio_bucket=get("PROD_MINIO_BUCKET", "my-workbench"),
            prod_workbench_container=get(
                "PROD_WORKBENCH_CONTAINER", "prod-workbench-backend"
            ),
            prod_ai_memory_path=get("PROD_AI_MEMORY_PATH", "/data/ai-memory"),
            prod_infra_env_file=get(
                "PROD_INFRA_ENV_FILE",
                "/home/marcus/project/infra-prod/.secrets/infra.env",
            ),
            common_pg_container=get("COMMON_PG_CONTAINER", "postgresql"),
            common_mirror_db=get("COMMON_MIRROR_DB", "my_workbench_prod_mirror"),
            common_dev_db=get("COMMON_DEV_DB", "my-workbench"),
            common_minio_container=get("COMMON_MINIO_CONTAINER", "minio"),
            common_minio_endpoint=get("COMMON_MINIO_ENDPOINT", "http://127.0.0.1:9000"),
            common_mirror_bucket=get(
                "COMMON_MIRROR_BUCKET", "my-workbench-prod-mirror"
            ),
            common_dev_bucket=get("COMMON_DEV_BUCKET", "my-workbench"),
            common_redis_container=get("COMMON_REDIS_CONTAINER", "redis"),
            common_minio_env_file=get(
                "COMMON_MINIO_ENV_FILE",
                str(_DEFAULT_REPO_ROOT / ".local/common-stack-20261118/minio.env"),
            ),
            extra_allowed_roots=extra_roots,
        )


def default_backup_config() -> dict[str, Any]:
    """Return default BackupConfig dictionary with exact camelCase fields."""
    return {
        "scheduleEnabled": False,
        "scheduleFrequency": "DAILY",
        "scheduleTime": "03:00",
        "scheduleDayOfWeek": 1,
        "scheduleIntervalHours": 24,
        "staleThresholdHours": 26,
        "includeAiMemory": True,
        "commonMirrorEnabled": True,
        "commonMirrorSyncMinio": True,
        "windowsArchiveEnabled": False,
        "windowsArchivePath": "",
        "windowsArchiveKeepCount": 14,
        "removableSubdir": "workbench-cold-backups",
    }


def _require_bool(raw: dict[str, Any], key: str, default: bool) -> bool:
    if key not in raw or raw[key] is None:
        return default
    val = raw[key]
    if not isinstance(val, bool):
        raise ValueError(f"{key} must be a boolean")
    return val


def _require_int(
    raw: dict[str, Any], key: str, default: int, minimum: int, maximum: int | None = None
) -> int:
    if key not in raw or raw[key] is None:
        return default
    val = raw[key]
    if isinstance(val, bool) or not isinstance(val, int):
        raise ValueError(f"{key} must be an integer")
    if val < minimum or (maximum is not None and val > maximum):
        bound = f"{minimum}..{maximum}" if maximum is not None else f">= {minimum}"
        raise ValueError(f"{key} must be {bound}")
    return val


def _require_str(raw: dict[str, Any], key: str, default: str) -> str:
    if key not in raw or raw[key] is None:
        return default
    val = raw[key]
    if not isinstance(val, str):
        raise ValueError(f"{key} must be a string")
    return val.strip()


def normalize_backup_config(
    raw: dict[str, Any],
    base: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Validate and normalize a BackupConfig dict."""
    if not isinstance(raw, dict):
        raise ValueError("config body must be a JSON object")
    defaults = default_backup_config() if base is None else dict(base)

    freq = _require_str(raw, "scheduleFrequency", defaults["scheduleFrequency"]).upper()
    if freq not in VALID_FREQUENCIES:
        raise ValueError(
            f"scheduleFrequency must be one of {sorted(VALID_FREQUENCIES)}"
        )

    sched_time = _require_str(raw, "scheduleTime", defaults["scheduleTime"])
    if not _TIME_RE.match(sched_time):
        raise ValueError("scheduleTime must match HH:MM (00:00..23:59)")

    subdir = _require_str(raw, "removableSubdir", defaults["removableSubdir"])
    if not subdir:
        raise ValueError("removableSubdir must not be empty")
    if any(ord(c) < 32 or ord(c) == 127 for c in subdir):
        raise ValueError("removableSubdir contains control characters")
    if subdir.startswith("/") or subdir.startswith("\\") or ".." in subdir.replace("\\", "/").split("/"):
        raise ValueError("removableSubdir must be a relative path without '..'")

    win_path = _require_str(raw, "windowsArchivePath", defaults["windowsArchivePath"])
    win_enabled = _require_bool(
        raw, "windowsArchiveEnabled", defaults["windowsArchiveEnabled"]
    )
    if win_enabled and not win_path:
        raise ValueError(
            "windowsArchivePath is required when windowsArchiveEnabled is true"
        )

    return {
        "scheduleEnabled": _require_bool(
            raw, "scheduleEnabled", defaults["scheduleEnabled"]
        ),
        "scheduleFrequency": freq,
        "scheduleTime": sched_time,
        "scheduleDayOfWeek": _require_int(
            raw, "scheduleDayOfWeek", defaults["scheduleDayOfWeek"], 1, 7
        ),
        "scheduleIntervalHours": _require_int(
            raw, "scheduleIntervalHours", defaults["scheduleIntervalHours"], 1, 720
        ),
        "staleThresholdHours": _require_int(
            raw, "staleThresholdHours", defaults["staleThresholdHours"], 1, 8760
        ),
        "includeAiMemory": _require_bool(
            raw, "includeAiMemory", defaults["includeAiMemory"]
        ),
        "commonMirrorEnabled": _require_bool(
            raw, "commonMirrorEnabled", defaults["commonMirrorEnabled"]
        ),
        "commonMirrorSyncMinio": _require_bool(
            raw, "commonMirrorSyncMinio", defaults["commonMirrorSyncMinio"]
        ),
        "windowsArchiveEnabled": win_enabled,
        "windowsArchivePath": win_path,
        "windowsArchiveKeepCount": _require_int(
            raw, "windowsArchiveKeepCount", defaults["windowsArchiveKeepCount"], 0, 365
        ),
        "removableSubdir": subdir,
    }


def _atomic_write_json(path: Path, payload: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp_path = path.with_name(f".{path.name}.tmp-{os.getpid()}-{threading.get_ident()}")
    data = json.dumps(payload, ensure_ascii=False, indent=2).encode("utf-8")
    try:
        with open(tmp_path, "wb") as fh:
            fh.write(data)
            fh.flush()
            os.fsync(fh.fileno())
        os.chmod(tmp_path, 0o600)
        os.replace(tmp_path, path)
    except Exception:
        try:
            tmp_path.unlink(missing_ok=True)
        except OSError:
            pass
        raise


class ConfigStore:
    """Thread-safe JSON persistence for config.json and runs.json (last 100 runs)."""

    def __init__(self, state_dir: Path, max_runs: int = MAX_STORED_RUNS) -> None:
        self.state_dir = Path(state_dir)
        self.config_path = self.state_dir / "config.json"
        self.runs_path = self.state_dir / "runs.json"
        self.max_runs = max_runs
        self._lock = threading.RLock()
        self.state_dir.mkdir(parents=True, exist_ok=True)

    def load_config(self) -> dict[str, Any]:
        with self._lock:
            if not self.config_path.is_file():
                return default_backup_config()
            try:
                raw = json.loads(self.config_path.read_text(encoding="utf-8"))
                return normalize_backup_config(raw)
            except Exception:
                return default_backup_config()

    def save_config(self, config: dict[str, Any]) -> dict[str, Any]:
        normalized = normalize_backup_config(config)
        with self._lock:
            _atomic_write_json(self.config_path, normalized)
        return copy.deepcopy(normalized)

    def load_runs(self) -> list[dict[str, Any]]:
        with self._lock:
            if not self.runs_path.is_file():
                return []
            try:
                data = json.loads(self.runs_path.read_text(encoding="utf-8"))
                if isinstance(data, list):
                    return data[: self.max_runs]
                return []
            except Exception:
                return []

    def upsert_run(self, run: dict[str, Any]) -> None:
        with self._lock:
            runs = self.load_runs()
            run_id = run.get("runId")
            snapshot = copy.deepcopy(run)
            replaced = False
            for idx, existing in enumerate(runs):
                if existing.get("runId") == run_id:
                    runs[idx] = snapshot
                    replaced = True
                    break
            if not replaced:
                runs.insert(0, snapshot)
            runs = runs[: self.max_runs]
            _atomic_write_json(self.runs_path, runs)

    def get_run(self, run_id: str) -> dict[str, Any] | None:
        with self._lock:
            for run in self.load_runs():
                if run.get("runId") == run_id:
                    return copy.deepcopy(run)
            return None

    def list_runs(self, limit: int = 30) -> list[dict[str, Any]]:
        limit = max(1, min(limit, self.max_runs))
        with self._lock:
            return copy.deepcopy(self.load_runs()[:limit])

    def get_last_success_run(self, run_type: str | None = None) -> dict[str, Any] | None:
        with self._lock:
            for run in self.load_runs():
                if run.get("status") != "SUCCESS":
                    continue
                if run_type is not None and run.get("runType") != run_type:
                    continue
                return copy.deepcopy(run)
            return None


class SingleFlightLock:
    """Non-blocking cross-process advisory lock using fcntl.flock."""

    def __init__(self, lock_path: Path) -> None:
        self.lock_path = Path(lock_path)
        self._fd: int | None = None
        self._mu = threading.Lock()

    def acquire(self) -> None:
        with self._mu:
            if self._fd is not None:
                raise RunBusyError("A backup or refresh operation is already running")
            self.lock_path.parent.mkdir(parents=True, exist_ok=True)
            fd = os.open(str(self.lock_path), os.O_CREAT | os.O_RDWR, 0o600)
            try:
                fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
            except BlockingIOError as exc:
                os.close(fd)
                raise RunBusyError(
                    "A backup or refresh operation is already running"
                ) from exc
            except Exception:
                os.close(fd)
                raise
            try:
                os.ftruncate(fd, 0)
                os.write(fd, f"{os.getpid()}\n".encode("ascii"))
            except OSError:
                pass
            self._fd = fd

    def release(self) -> None:
        with self._mu:
            if self._fd is None:
                return
            fd = self._fd
            self._fd = None
            try:
                fcntl.flock(fd, fcntl.LOCK_UN)
            finally:
                os.close(fd)

    @property
    def is_held(self) -> bool:
        with self._mu:
            return self._fd is not None
