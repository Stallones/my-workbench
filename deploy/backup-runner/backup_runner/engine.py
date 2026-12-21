"""Core backup, sync, mirror, dev-refresh, cross-store audit, and scheduler engine."""

from __future__ import annotations

import copy
import dataclasses
import hashlib
import io
import json
import logging
import os
import posixpath
import re
import secrets
import shutil
import subprocess
import tarfile
import tempfile
import threading
import time
import urllib.parse
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Callable

from . import RUNNER_VERSION
from .config_store import (
    ConfigStore,
    RunBusyError,
    RunnerEnv,
    SingleFlightLock,
    normalize_backup_config,
    parse_env_file,
)
from .drives import (
    list_drives,
    validate_archive_target_path,
    validate_removable_target,
)
from .integrity import (
    fsync_tree,
    prune_old_snapshots,
    utc_now_iso,
    verify_sha256sums,
    verify_snapshot,
    write_sha256sums,
)
from .s3_client import S3SigV4Client

logger = logging.getLogger("backup_runner")

_IDENT_RE = re.compile(r"^[A-Za-z0-9_-]+$")
_VALID_TARGETS = frozenset({"COMMON_MIRROR", "WINDOWS_ARCHIVE", "REMOVABLE_MEDIA"})
_SCHEDULE_WINDOW_SECONDS = 120
_S3_FILE_CLIENT_CLASS = "cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig"
AI_CRYPTO_KEY_REMINDER = (
    "AI_CRYPTO_KEY is NOT stored in this backup. Keep AI_CRYPTO_KEY externally "
    "to decrypt erp_ai_model_config secrets after restore."
)
DEV_REFRESH_RESTART_REMINDER = (
    "DEV database refreshed from prod mirror. Restart the local dev backend so "
    "Flyway applies any dev-ahead migrations."
)


class DirectionLockError(RuntimeError):
    """Hard safety fuse raised when an operation attempts to write to a forbidden target."""


class ValidationError(ValueError):
    """Raised on invalid request parameters."""


@dataclasses.dataclass
class CommandResult:
    returncode: int
    stdout: bytes = b""
    stderr: bytes = b""

    @property
    def stdout_text(self) -> str:
        return self.stdout.decode("utf-8", errors="replace")

    @property
    def stderr_text(self) -> str:
        return self.stderr.decode("utf-8", errors="replace")


class SubprocessCommandRunner:
    """Default command runner delegating to subprocess.run."""

    def run(
        self,
        args: list[str],
        *,
        input_bytes: bytes | None = None,
        stdin_path: Path | None = None,
        stdout_path: Path | None = None,
        timeout: float | None = None,
    ) -> CommandResult:
        stdin_fh = None
        stdout_fh = None
        try:
            if stdin_path is not None:
                stdin_fh = open(stdin_path, "rb")
            if stdout_path is not None:
                stdout_path.parent.mkdir(parents=True, exist_ok=True)
                stdout_fh = open(stdout_path, "wb")
            proc = subprocess.run(
                args,
                input=None if stdin_fh is not None else input_bytes,
                stdin=stdin_fh,
                stdout=stdout_fh if stdout_fh is not None else subprocess.PIPE,
                stderr=subprocess.PIPE,
                timeout=timeout,
                check=False,
            )
            if stdout_fh is not None:
                stdout_fh.flush()
                os.fsync(stdout_fh.fileno())
            return CommandResult(
                returncode=proc.returncode,
                stdout=b"" if stdout_fh is not None else (proc.stdout or b""),
                stderr=proc.stderr or b"",
            )
        finally:
            if stdin_fh is not None:
                stdin_fh.close()
            if stdout_fh is not None:
                stdout_fh.close()


def quote_ident(name: str) -> str:
    """Safely validate and double-quote a PostgreSQL identifier."""
    if not name or not _IDENT_RE.match(name):
        raise ValueError(f"Unsafe PostgreSQL identifier: {name!r}")
    return f'"{name}"'


def normalize_endpoint(endpoint: str) -> str:
    parsed = urllib.parse.urlparse(endpoint.strip().rstrip("/"))
    scheme = parsed.scheme.lower()
    host = (parsed.hostname or "").lower()
    port = parsed.port
    if port is None:
        port = 443 if scheme == "https" else 80
    path = parsed.path.rstrip("/")
    return f"{scheme}://{host}:{port}{path}"


def assert_safe_pg_target(
    target_container: str,
    target_db: str,
    source_container: str,
    source_db: str,
) -> None:
    """Hard safety fuse: forbid any write targeting prod-* or source PG."""
    tc = (target_container or "").strip()
    td = (target_db or "").strip()
    sc = (source_container or "").strip()
    sd = (source_db or "").strip()
    if not tc or not td:
        raise DirectionLockError("Target PostgreSQL container and database must not be empty")
    if tc.lower().startswith("prod-"):
        raise DirectionLockError(
            f"Direction lock blocked write to prod container '{tc}'"
        )
    if sc and tc.lower() == sc.lower():
        raise DirectionLockError(
            f"Direction lock blocked write to source container '{tc}'"
        )
    if sc and tc.lower() == sc.lower() and sd and td == sd:
        raise DirectionLockError(
            f"Direction lock blocked write to source database '{td}' on '{tc}'"
        )


def assert_safe_minio_target(
    target_endpoint: str,
    target_bucket: str,
    source_endpoint: str,
    target_container: str = "",
) -> None:
    """Hard safety fuse: forbid any write targeting prod-* or source MinIO."""
    tc = (target_container or "").strip()
    te = (target_endpoint or "").strip()
    tb = (target_bucket or "").strip()
    se = (source_endpoint or "").strip()
    if not te or not tb:
        raise DirectionLockError("Target MinIO endpoint and bucket must not be empty")
    if tc.lower().startswith("prod-"):
        raise DirectionLockError(
            f"Direction lock blocked write to prod MinIO container '{tc}'"
        )
    if se and normalize_endpoint(te) == normalize_endpoint(se):
        raise DirectionLockError(
            f"Direction lock blocked write to source MinIO endpoint '{te}'"
        )


def assert_safe_mirror_target(
    target_container: str,
    target_db: str,
    target_minio_container: str,
    target_minio_endpoint: str,
    target_bucket: str,
    env: RunnerEnv,
) -> None:
    """Ensure COMMON_MIRROR writes only to mirror DB/bucket and never to dev or prod."""
    assert_safe_pg_target(
        target_container, target_db, env.prod_pg_container, env.prod_pg_db
    )
    if target_db != env.common_mirror_db:
        raise DirectionLockError(
            f"COMMON_MIRROR must write only to '{env.common_mirror_db}', got '{target_db}'"
        )
    if target_db == env.common_dev_db:
        raise DirectionLockError(
            f"COMMON_MIRROR must NEVER write to dev database '{env.common_dev_db}'"
        )
    assert_safe_minio_target(
        target_minio_endpoint,
        target_bucket,
        env.prod_minio_endpoint,
        target_container=target_minio_container,
    )
    if target_bucket != env.common_mirror_bucket:
        raise DirectionLockError(
            f"COMMON_MIRROR must write only to bucket '{env.common_mirror_bucket}', got '{target_bucket}'"
        )
    if target_bucket == env.common_dev_bucket:
        raise DirectionLockError(
            f"COMMON_MIRROR must NEVER write to dev bucket '{env.common_dev_bucket}'"
        )


def assert_safe_dev_refresh_target(
    target_container: str,
    target_db: str,
    target_minio_container: str,
    target_minio_endpoint: str,
    target_bucket: str,
    env: RunnerEnv,
) -> None:
    """Ensure DEV_REFRESH writes only to common dev DB/bucket and never to prod."""
    assert_safe_pg_target(
        target_container, target_db, env.prod_pg_container, env.prod_pg_db
    )
    if target_db != env.common_dev_db:
        raise DirectionLockError(
            f"DEV_REFRESH must write only to '{env.common_dev_db}', got '{target_db}'"
        )
    assert_safe_minio_target(
        target_minio_endpoint,
        target_bucket,
        env.prod_minio_endpoint,
        target_container=target_minio_container,
    )
    if target_bucket != env.common_dev_bucket:
        raise DirectionLockError(
            f"DEV_REFRESH must write only to bucket '{env.common_dev_bucket}', got '{target_bucket}'"
        )


def evaluate_cross_store_check(
    db_active_paths: list[str] | None,
    minio_keys: set[str],
) -> dict[str, Any]:
    """Compare active DB S3 file paths against captured MinIO object keys."""
    if db_active_paths is None:
        return {
            "checked": False,
            "passed": True,
            "dbActiveFileCount": 0,
            "minioObjectCount": len(minio_keys),
            "missingObjects": [],
            "extraObjectsCount": len(minio_keys),
            "message": "infra_file table unavailable; cross-store check skipped",
        }
    db_set = {p for p in db_active_paths if p}
    missing = sorted(db_set - minio_keys)
    extra_count = len(minio_keys - db_set)
    passed = len(missing) == 0
    if passed:
        msg = (
            f"All {len(db_set)} active DB file(s) exist in MinIO snapshot "
            f"({len(minio_keys)} objects, {extra_count} extra)."
        )
    else:
        sample = ", ".join(missing[:5])
        msg = (
            f"Cross-store check FAILED: {len(missing)} active DB file(s) missing "
            f"from MinIO snapshot (sample: {sample})"
        )
    return {
        "checked": True,
        "passed": passed,
        "dbActiveFileCount": len(db_set),
        "minioObjectCount": len(minio_keys),
        "missingObjects": missing,
        "extraObjectsCount": extra_count,
        "message": msg,
    }


def _parse_iso_dt(value: str | None) -> datetime | None:
    if not value:
        return None
    text = value.strip()
    if text.endswith("Z"):
        text = text[:-1] + "+00:00"
    dt = datetime.fromisoformat(text)
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return dt


def compute_schedule_state(
    config: dict[str, Any],
    last_success_at: datetime | None,
    now: datetime | None = None,
) -> dict[str, Any]:
    """Compute stale status, missedScheduleWindow, nextScheduledAt, and shouldTriggerNow.

    Implements strict NO-CATCH-UP semantics: if the scheduled window passed by more
    than `_SCHEDULE_WINDOW_SECONDS` without a successful run, `missedScheduleWindow`
    is set to True and `shouldTriggerNow` stays False.
    """
    current = now if now is not None else datetime.now().astimezone()
    if current.tzinfo is None:
        current = current.replace(tzinfo=datetime.now().astimezone().tzinfo)
    local_tz = current.tzinfo
    last_local = last_success_at.astimezone(local_tz) if last_success_at else None

    hours_since: float | None = None
    if last_local is not None:
        hours_since = round((current - last_local).total_seconds() / 3600.0, 2)

    if not config.get("scheduleEnabled"):
        return {
            "stale": False,
            "staleReason": None,
            "missedScheduleWindow": False,
            "hoursSinceLastSuccess": hours_since,
            "nextScheduledAt": None,
            "shouldTriggerNow": False,
        }

    stale_threshold = int(config.get("staleThresholdHours", 26))
    stale = False
    stale_reason: str | None = None
    if last_local is None:
        stale = True
        stale_reason = "No successful backup has ever completed"
    elif hours_since is not None and hours_since > stale_threshold:
        stale = True
        stale_reason = (
            f"Last successful backup was {hours_since:.1f}h ago "
            f"(threshold: {stale_threshold}h)"
        )

    freq = str(config.get("scheduleFrequency", "DAILY")).upper()
    hh_str, mm_str = str(config.get("scheduleTime", "03:00")).split(":")
    hh, mm = int(hh_str), int(mm_str)

    missed = False
    should_trigger = False
    next_sched: datetime | None = None

    if freq == "DAILY":
        today_slot = current.replace(hour=hh, minute=mm, second=0, microsecond=0)
        if current >= today_slot:
            prev_slot = today_slot
            next_sched = today_slot + timedelta(days=1)
        else:
            prev_slot = today_slot - timedelta(days=1)
            next_sched = today_slot

        delta_sec = (current - prev_slot).total_seconds()
        ran_after_prev = last_local is not None and last_local >= prev_slot
        if not ran_after_prev:
            if 0 <= delta_sec <= _SCHEDULE_WINDOW_SECONDS:
                should_trigger = True
            elif delta_sec > _SCHEDULE_WINDOW_SECONDS:
                missed = True

    elif freq == "WEEKLY":
        target_isoweekday = int(config.get("scheduleDayOfWeek", 1))  # 1=Mon..7=Sun
        days_since_target = (current.isoweekday() - target_isoweekday) % 7
        candidate = (current - timedelta(days=days_since_target)).replace(
            hour=hh, minute=mm, second=0, microsecond=0
        )
        if current >= candidate:
            prev_slot = candidate
            next_sched = candidate + timedelta(days=7)
        else:
            prev_slot = candidate - timedelta(days=7)
            next_sched = candidate

        delta_sec = (current - prev_slot).total_seconds()
        ran_after_prev = last_local is not None and last_local >= prev_slot
        if not ran_after_prev:
            if 0 <= delta_sec <= _SCHEDULE_WINDOW_SECONDS:
                should_trigger = True
            elif delta_sec > _SCHEDULE_WINDOW_SECONDS:
                missed = True

    elif freq == "INTERVAL_HOURS":
        interval_h = int(config.get("scheduleIntervalHours", 24))
        interval = timedelta(hours=interval_h)
        if last_local is None:
            missed = True
            next_sched = None
        else:
            due_at = last_local + interval
            next_sched = due_at
            delta_sec = (current - due_at).total_seconds()
            if 0 <= delta_sec <= _SCHEDULE_WINDOW_SECONDS:
                should_trigger = True
            elif delta_sec > _SCHEDULE_WINDOW_SECONDS:
                missed = True

    if missed and stale and stale_reason:
        stale_reason = f"{stale_reason}; scheduled window missed (no auto catch-up)"
    elif missed and not stale:
        stale_reason = "Scheduled backup window was missed (no auto catch-up)"

    return {
        "stale": stale,
        "staleReason": stale_reason,
        "missedScheduleWindow": missed,
        "hoursSinceLastSuccess": hours_since,
        "nextScheduledAt": next_sched.astimezone(timezone.utc)
        .isoformat()
        .replace("+00:00", "Z")
        if next_sched
        else None,
        "shouldTriggerNow": should_trigger,
    }


def _extract_minio_creds(env_vars: dict[str, str]) -> tuple[str, str]:
    user = (
        env_vars.get("MINIO_ROOT_USER")
        or env_vars.get("MINIO_ACCESS_KEY")
        or env_vars.get("S3_ACCESS_KEY")
        or ""
    )
    password = (
        env_vars.get("MINIO_ROOT_PASSWORD")
        or env_vars.get("MINIO_SECRET_KEY")
        or env_vars.get("S3_SECRET_KEY")
        or ""
    )
    return user, password


def _build_dev_s3_config_json(
    existing_raw: str | None,
    endpoint: str,
    bucket: str,
    access_key: str,
    access_secret: str,
) -> str:
    """Build updated S3FileClientConfig JSON preserving Jackson @class."""
    payload: dict[str, Any] = {}
    if existing_raw:
        try:
            parsed = json.loads(existing_raw)
            if isinstance(parsed, dict):
                payload.update(parsed)
        except json.JSONDecodeError:
            pass
    clean_ep = endpoint.rstrip("/")
    payload["@class"] = payload.get("@class") or _S3_FILE_CLIENT_CLASS
    payload["endpoint"] = clean_ep
    payload["domain"] = f"{clean_ep}/{bucket}"
    payload["bucket"] = bucket
    payload["accessKey"] = access_key
    payload["accessSecret"] = access_secret
    payload["enablePathStyleAccess"] = True
    payload["enablePublicAccess"] = False
    payload["region"] = "us-east-1"
    return json.dumps(payload, ensure_ascii=False)


def _copy_snapshot_files(src: Path, dst: Path) -> int:
    """Copy all files from src snapshot staging dir into dst and return bytes written."""
    total_bytes = 0
    dst.mkdir(parents=True, exist_ok=True)
    for root, dirs, files in os.walk(src):
        rel_root = Path(root).relative_to(src)
        target_root = dst / rel_root
        target_root.mkdir(parents=True, exist_ok=True)
        for d in dirs:
            (target_root / d).mkdir(parents=True, exist_ok=True)
        for f in files:
            src_file = Path(root) / f
            dst_file = target_root / f
            shutil.copyfile(src_file, dst_file)
            total_bytes += dst_file.stat().st_size
    return total_bytes


def _default_s3_factory(
    endpoint: str, access_key: str, secret_key: str, region: str = "us-east-1"
) -> S3SigV4Client:
    return S3SigV4Client(endpoint, access_key, secret_key, region=region)


class _StepTracker:
    """Helper to append and update StepLog entries inside a BackupRun dict."""

    def __init__(self, run: dict[str, Any], on_update: Callable[[], None]) -> None:
        self._run = run
        self._on_update = on_update

    def start(self, step_key: str, step_name: str, message: str = "") -> dict[str, Any]:
        step = {
            "stepKey": step_key,
            "stepName": step_name,
            "status": "RUNNING",
            "startedAt": utc_now_iso(),
            "finishedAt": None,
            "durationMs": 0,
            "message": message,
        }
        self._run["steps"].append(step)
        self._on_update()
        return step

    def finish(
        self,
        step: dict[str, Any],
        status: str,
        message: str = "",
        started_monotonic: float | None = None,
    ) -> None:
        step["status"] = status
        step["finishedAt"] = utc_now_iso()
        if started_monotonic is not None:
            step["durationMs"] = int((time.monotonic() - started_monotonic) * 1000)
        if message:
            step["message"] = message
        self._on_update()


class BackupEngine:
    """Orchestrates layered backups, integrity verification, mirror sync, dev refresh, and scheduling."""

    def __init__(
        self,
        env: RunnerEnv,
        *,
        store: ConfigStore | None = None,
        cmd_runner: SubprocessCommandRunner | None = None,
        s3_client_factory: Callable[..., S3SigV4Client] | None = None,
        pg_toc_verifier: Callable[[Path], tuple[bool, int, str]] | None = None,
        drives_lister: Callable[[], list[dict[str, Any]]] | None = None,
        now_fn: Callable[[], datetime] | None = None,
        enable_scheduler: bool = True,
    ) -> None:
        self.env = env
        self.store = store or ConfigStore(env.state_dir)
        self.lock = SingleFlightLock(env.state_dir / "runner.lock")
        self.cmd = cmd_runner or SubprocessCommandRunner()
        self.s3_factory = s3_client_factory or _default_s3_factory
        self._pg_toc_verifier = pg_toc_verifier or self.verify_pg_dump_toc
        self._drives_lister = drives_lister or list_drives
        self._now_fn = now_fn or (lambda: datetime.now().astimezone())

        self._active_mu = threading.RLock()
        self._active_run: dict[str, Any] | None = None
        self._stop_event = threading.Event()
        self._scheduler_thread: threading.Thread | None = None
        self._last_trigger_stamp: str | None = None

        if enable_scheduler:
            self.start_scheduler()

    def start_scheduler(self) -> None:
        if self._scheduler_thread is not None and self._scheduler_thread.is_alive():
            return
        self._stop_event.clear()
        self._scheduler_thread = threading.Thread(
            target=self._scheduler_loop,
            name="backup-runner-scheduler",
            daemon=True,
        )
        self._scheduler_thread.start()

    def stop_scheduler(self) -> None:
        self._stop_event.set()
        if self._scheduler_thread is not None:
            self._scheduler_thread.join(timeout=2.0)

    def _scheduler_loop(self) -> None:
        while not self._stop_event.wait(30.0):
            try:
                self.tick_scheduler()
            except Exception:
                logger.exception("Scheduler tick failed")

    def tick_scheduler(self, now: datetime | None = None) -> bool:
        """Evaluate scheduled backup window once (no catch-up). Returns True if triggered."""
        config = self.store.load_config()
        if not config.get("scheduleEnabled"):
            return False
        current = now or self._now_fn()
        last_success = self.store.get_last_success_run(run_type="BACKUP")
        last_dt = _parse_iso_dt(last_success.get("finishedAt")) if last_success else None
        state = compute_schedule_state(config, last_dt, now=current)
        if not state["shouldTriggerNow"]:
            return False
        minute_key = current.strftime("%Y%m%d-%H%M")
        if self._last_trigger_stamp == minute_key:
            return False
        targets: list[str] = []
        if config.get("commonMirrorEnabled"):
            targets.append("COMMON_MIRROR")
        if config.get("windowsArchiveEnabled"):
            targets.append("WINDOWS_ARCHIVE")
        if not targets:
            return False
        try:
            self.start_backup_run(
                targets=targets,
                include_ai_memory=bool(config.get("includeAiMemory", True)),
                triggered_by="SCHEDULER",
            )
            self._last_trigger_stamp = minute_key
            return True
        except RunBusyError:
            return False

    # ------------------------------------------------------------------
    # Public API methods (used by HTTP server)
    # ------------------------------------------------------------------

    def get_config(self) -> dict[str, Any]:
        return self.store.load_config()

    def update_config(self, raw_config: dict[str, Any]) -> dict[str, Any]:
        current = self.store.load_config()
        updated = normalize_backup_config(raw_config, base=current)
        if updated["windowsArchivePath"]:
            updated["windowsArchivePath"] = validate_archive_target_path(
                updated["windowsArchivePath"],
                extra_allowed_roots=self.env.extra_allowed_roots,
            )
        return self.store.save_config(updated)

    def get_drives(self) -> list[dict[str, Any]]:
        return self._drives_lister()

    def list_runs(self, limit: int = 30) -> list[dict[str, Any]]:
        return self.store.list_runs(limit=limit)

    def get_run(self, run_id: str) -> dict[str, Any] | None:
        with self._active_mu:
            if self._active_run and self._active_run.get("runId") == run_id:
                return copy.deepcopy(self._active_run)
        return self.store.get_run(run_id)

    def get_status(self) -> dict[str, Any]:
        config = self.store.load_config()
        with self._active_mu:
            active_run = copy.deepcopy(self._active_run)
        last_success = self.store.get_last_success_run(run_type="BACKUP")
        last_dt = _parse_iso_dt(last_success.get("finishedAt")) if last_success else None
        sched = compute_schedule_state(config, last_dt, now=self._now_fn())
        mirror_info = self.query_common_mirror_info()
        return {
            "runnerOnline": True,
            "runnerVersion": RUNNER_VERSION,
            "runnerMessage": "Running" if active_run else "Idle",
            "stale": sched["stale"],
            "staleReason": sched["staleReason"],
            "missedScheduleWindow": sched["missedScheduleWindow"],
            "hoursSinceLastSuccess": sched["hoursSinceLastSuccess"],
            "nextScheduledAt": sched["nextScheduledAt"],
            "activeRun": active_run,
            "lastSuccessRun": last_success,
            "commonMirrorInfo": mirror_info,
            "config": config,
        }

    def verify(self, snapshot_path: str) -> dict[str, Any]:
        return verify_snapshot(
            snapshot_path,
            pg_toc_verifier=self._pg_toc_verifier,
            extra_allowed_roots=self.env.extra_allowed_roots,
        )

    def start_backup_run(
        self,
        *,
        targets: list[str],
        windows_archive_path: str | None = None,
        windows_archive_keep_count: int | None = None,
        removable_mount_path: str | None = None,
        removable_subdir: str | None = None,
        include_ai_memory: bool | None = None,
        triggered_by: str = "MANUAL",
        background: bool = True,
    ) -> dict[str, Any]:
        if not isinstance(targets, list) or not targets:
            raise ValidationError("targets must be a non-empty list")
        clean_targets: list[str] = []
        for t in targets:
            if not isinstance(t, str) or t not in _VALID_TARGETS:
                raise ValidationError(
                    f"Unsupported target {t!r}; allowed: {sorted(_VALID_TARGETS)}"
                )
            if t not in clean_targets:
                clean_targets.append(t)

        config = self.store.load_config()
        resolved_win_path: str | None = None
        win_keep_count: int = int(config.get("windowsArchiveKeepCount", 14))
        if "WINDOWS_ARCHIVE" in clean_targets:
            inline_win = (
                windows_archive_path.strip()
                if isinstance(windows_archive_path, str)
                else ""
            )
            raw_win = inline_win or config.get("windowsArchivePath", "")
            if not raw_win:
                raise ValidationError("windowsArchivePath is not configured")
            resolved_win_path = validate_archive_target_path(
                raw_win, extra_allowed_roots=self.env.extra_allowed_roots
            )
            if windows_archive_keep_count is not None:
                if (
                    isinstance(windows_archive_keep_count, bool)
                    or not isinstance(windows_archive_keep_count, int)
                    or windows_archive_keep_count < 0
                    or windows_archive_keep_count > 365
                ):
                    raise ValidationError(
                        "windowsArchiveKeepCount must be an integer between 0 and 365"
                    )
                win_keep_count = windows_archive_keep_count

        resolved_rem_path: str | None = None
        if "REMOVABLE_MEDIA" in clean_targets:
            if not removable_mount_path:
                raise ValidationError(
                    "removableMountPath is required for REMOVABLE_MEDIA target"
                )
            sub = removable_subdir or config.get("removableSubdir", "workbench-cold-backups")
            resolved_rem_path = validate_removable_target(
                removable_mount_path,
                sub,
                extra_allowed_roots=self.env.extra_allowed_roots,
            )

        if "COMMON_MIRROR" in clean_targets:
            assert_safe_mirror_target(
                self.env.common_pg_container,
                self.env.common_mirror_db,
                self.env.common_minio_container,
                self.env.common_minio_endpoint,
                self.env.common_mirror_bucket,
                self.env,
            )

        use_ai_memory = (
            bool(config.get("includeAiMemory", True))
            if include_ai_memory is None
            else bool(include_ai_memory)
        )

        # Acquire single-flight lock before returning 202.
        self.lock.acquire()
        stamp = self._now_fn().strftime("%Y%m%d-%H%M%S")
        run_id = f"bk-{stamp}-{secrets.token_hex(3)}"
        run = self._new_run_record(
            run_id=run_id,
            run_type="BACKUP",
            triggered_by=triggered_by,
            targets=clean_targets,
            snapshot_stamp=stamp,
        )
        with self._active_mu:
            self._active_run = run
        self.store.upsert_run(run)

        def worker() -> None:
            try:
                self._execute_backup_run(
                    run=run,
                    config=config,
                    targets=clean_targets,
                    stamp=stamp,
                    win_path=resolved_win_path,
                    win_keep_count=win_keep_count,
                    rem_path=resolved_rem_path,
                    include_ai_memory=use_ai_memory,
                )
            finally:
                with self._active_mu:
                    self._active_run = None
                self.lock.release()

        if background:
            thread = threading.Thread(
                target=worker, name=f"backup-run-{run_id}", daemon=True
            )
            thread.start()
            return copy.deepcopy(run)
        worker()
        return copy.deepcopy(self.store.get_run(run_id) or run)

    def start_dev_refresh(
        self,
        *,
        confirm_text: str,
        sync_minio: bool = True,
        triggered_by: str = "MANUAL",
        background: bool = True,
    ) -> dict[str, Any]:
        if confirm_text != "REFRESH_DEV":
            raise ValidationError("confirmText must equal 'REFRESH_DEV'")

        assert_safe_dev_refresh_target(
            self.env.common_pg_container,
            self.env.common_dev_db,
            self.env.common_minio_container,
            self.env.common_minio_endpoint,
            self.env.common_dev_bucket,
            self.env,
        )

        self.lock.acquire()
        stamp = self._now_fn().strftime("%Y%m%d-%H%M%S")
        run_id = f"rf-{stamp}-{secrets.token_hex(3)}"
        run = self._new_run_record(
            run_id=run_id,
            run_type="DEV_REFRESH",
            triggered_by=triggered_by,
            targets=["DEV_REFRESH"],
            snapshot_stamp=stamp,
        )
        with self._active_mu:
            self._active_run = run
        self.store.upsert_run(run)

        def worker() -> None:
            try:
                self._execute_dev_refresh(run=run, sync_minio=sync_minio)
            finally:
                with self._active_mu:
                    self._active_run = None
                self.lock.release()

        if background:
            thread = threading.Thread(
                target=worker, name=f"dev-refresh-{run_id}", daemon=True
            )
            thread.start()
            return copy.deepcopy(run)
        worker()
        return copy.deepcopy(self.store.get_run(run_id) or run)

    # ------------------------------------------------------------------
    # Internal run execution
    # ------------------------------------------------------------------

    def _new_run_record(
        self,
        *,
        run_id: str,
        run_type: str,
        triggered_by: str,
        targets: list[str],
        snapshot_stamp: str,
    ) -> dict[str, Any]:
        return {
            "runId": run_id,
            "runType": run_type,
            "status": "RUNNING",
            "triggeredBy": triggered_by,
            "targets": list(targets),
            "snapshotStamp": snapshot_stamp,
            "startedAt": utc_now_iso(),
            "finishedAt": None,
            "durationMs": 0,
            "sourceFlywayVersion": None,
            "pgDumpBytes": 0,
            "minioObjectCount": 0,
            "minioTotalBytes": 0,
            "aiMemoryFileCount": 0,
            "aiMemoryTotalBytes": 0,
            "crossStoreCheck": {
                "checked": False,
                "passed": False,
                "dbActiveFileCount": 0,
                "minioObjectCount": 0,
                "missingObjects": [],
                "extraObjectsCount": 0,
                "message": "Pending",
            },
            "targetResults": [],
            "steps": [],
            "errorMessage": None,
            "recoveryReminders": [AI_CRYPTO_KEY_REMINDER],
        }

    def _persist_run(self, run: dict[str, Any]) -> None:
        with self._active_mu:
            self._active_run = run
        self.store.upsert_run(run)

    def _load_prod_minio_creds(self) -> tuple[str, str]:
        vars_map = parse_env_file(self.env.prod_infra_env_file)
        user, password = _extract_minio_creds(vars_map)
        if not user or not password:
            raise RuntimeError(
                f"MinIO credentials missing in {self.env.prod_infra_env_file}"
            )
        return user, password

    def _load_common_minio_creds(self) -> tuple[str, str]:
        vars_map = parse_env_file(self.env.common_minio_env_file)
        user, password = _extract_minio_creds(vars_map)
        if not user or not password:
            raise RuntimeError(
                f"Common MinIO credentials missing in {self.env.common_minio_env_file}"
            )
        return user, password

    def _exec_pg_readonly_query(self, container: str, db: str, sql: str) -> str:
        res = self.cmd.run(
            [
                "docker",
                "exec",
                "-e",
                "PGOPTIONS=-c default_transaction_read_only=on",
                container,
                "psql",
                "-U",
                "postgres",
                "-d",
                db,
                "-v",
                "ON_ERROR_STOP=1",
                "-t",
                "-A",
                "-c",
                sql,
            ]
        )
        if res.returncode != 0:
            raise RuntimeError(
                f"Read-only PG query failed on {container}/{db}: {res.stderr_text.strip()}"
            )
        return res.stdout_text.strip()

    def _exec_pg_write_sql(
        self, container: str, db: str, sql: str, *, allow_prod_check: bool = True
    ) -> str:
        if allow_prod_check:
            assert_safe_pg_target(
                container, db, self.env.prod_pg_container, self.env.prod_pg_db
            )
        res = self.cmd.run(
            [
                "docker",
                "exec",
                container,
                "psql",
                "-U",
                "postgres",
                "-d",
                db,
                "-v",
                "ON_ERROR_STOP=1",
                "-t",
                "-A",
                "-c",
                sql,
            ]
        )
        if res.returncode != 0:
            raise RuntimeError(
                f"PG SQL failed on {container}/{db}: {res.stderr_text.strip()}"
            )
        return res.stdout_text.strip()

    def _capture_pg_metadata(self, container: str, db: str) -> tuple[str | None, dict[str, int], list[str] | None]:
        # Flyway version
        flyway_version: str | None = None
        has_flyway = self._exec_pg_readonly_query(
            container,
            db,
            "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL;",
        )
        if has_flyway == "t":
            fw_out = self._exec_pg_readonly_query(
                container,
                db,
                "SELECT version FROM flyway_schema_history WHERE success = true "
                "ORDER BY installed_rank DESC LIMIT 1;",
            )
            flyway_version = fw_out or None

        # Table counts via pg_stat_user_tables / exact count for small reliable set
        counts_raw = self._exec_pg_readonly_query(
            container,
            db,
            "SELECT COALESCE(json_object_agg(relname, n_live_tup), '{}'::json)::text "
            "FROM pg_stat_user_tables WHERE schemaname = 'public';",
        )
        table_counts: dict[str, int] = {}
        if counts_raw:
            parsed = json.loads(counts_raw)
            if isinstance(parsed, dict):
                table_counts = {str(k): int(v) for k, v in parsed.items()}

        # Active S3 file paths
        active_paths: list[str] | None = None
        has_infra_file = self._exec_pg_readonly_query(
            container,
            db,
            "SELECT (to_regclass('public.infra_file') IS NOT NULL "
            "AND to_regclass('public.infra_file_config') IS NOT NULL);",
        )
        if has_infra_file == "t":
            raw_paths = self._exec_pg_readonly_query(
                container,
                db,
                "SELECT DISTINCT path FROM infra_file f "
                "JOIN infra_file_config fc ON fc.id = f.config_id "
                "WHERE f.deleted = 0 AND fc.storage = 20 ORDER BY path;",
            )
            active_paths = [line for line in raw_paths.splitlines() if line]
        return flyway_version, table_counts, active_paths

    def _capture_pg_dump(self, container: str, db: str, dump_path: Path) -> int:
        res = self.cmd.run(
            [
                "docker",
                "exec",
                "-e",
                "PGOPTIONS=-c default_transaction_read_only=on",
                container,
                "pg_dump",
                "-U",
                "postgres",
                "-d",
                db,
                "-Fc",
                "--no-owner",
                "--no-acl",
            ],
            stdout_path=dump_path,
        )
        if res.returncode != 0:
            raise RuntimeError(
                f"pg_dump failed on {container}/{db}: {res.stderr_text.strip()}"
            )
        size = dump_path.stat().st_size if dump_path.is_file() else 0
        if size <= 0:
            raise RuntimeError("pg_dump produced an empty file")
        return size

    def _capture_minio_tar(
        self,
        endpoint: str,
        bucket: str,
        access_key: str,
        secret_key: str,
        tar_path: Path,
        objects_json_path: Path,
    ) -> tuple[list[dict[str, Any]], int]:
        client = self.s3_factory(endpoint, access_key, secret_key, "us-east-1")
        objs = client.list_objects(bucket)
        tar_path.parent.mkdir(parents=True, exist_ok=True)
        manifest_items: list[dict[str, Any]] = []
        total_bytes = 0

        with tarfile.open(tar_path, mode="w", format=tarfile.PAX_FORMAT) as tf:
            for obj in sorted(objs, key=lambda o: o.key):
                data = client.get_object_bytes(bucket, obj.key)
                sha_hex = hashlib.sha256(data).hexdigest()
                info = tarfile.TarInfo(name=obj.key)
                info.size = len(data)
                info.mtime = int(time.time())
                tf.addfile(info, io.BytesIO(data))
                manifest_items.append(
                    {"key": obj.key, "size": len(data), "sha256": sha_hex}
                )
                total_bytes += len(data)

        objects_json_path.write_text(
            json.dumps(manifest_items, ensure_ascii=False, indent=2),
            encoding="utf-8",
        )
        return manifest_items, total_bytes

    def _capture_ai_memory(
        self, container: str, ai_memory_path: str, dest_dir: Path
    ) -> tuple[bool, int, int, str | None]:
        """Capture AI memory dir as uncompressed TAR.

        Returns (included, file_count, total_bytes, warning_message).
        """
        exists_res = self.cmd.run(
            ["docker", "exec", container, "test", "-d", ai_memory_path]
        )
        if exists_res.returncode != 0:
            return (
                False,
                0,
                0,
                f"AI memory directory '{ai_memory_path}' not found in '{container}'; skipped.",
            )

        dest_dir.mkdir(parents=True, exist_ok=True)
        tar_path = dest_dir / "ai-memory.tar"
        parent = posixpath.dirname(ai_memory_path.rstrip("/")) or "/"
        base = posixpath.basename(ai_memory_path.rstrip("/"))
        res = self.cmd.run(
            ["docker", "exec", container, "tar", "-cf", "-", "-C", parent, base],
            stdout_path=tar_path,
        )
        if res.returncode != 0:
            raise RuntimeError(
                f"AI memory tar failed on {container}:{ai_memory_path}: {res.stderr_text.strip()}"
            )

        files_list: list[dict[str, Any]] = []
        total_bytes = 0
        with tarfile.open(tar_path, mode="r:") as tf:
            for member in tf.getmembers():
                if member.isfile():
                    files_list.append({"path": member.name, "size": member.size})
                    total_bytes += member.size
        (dest_dir / "files.json").write_text(
            json.dumps(files_list, ensure_ascii=False, indent=2),
            encoding="utf-8",
        )
        return True, len(files_list), total_bytes, None

    def verify_pg_dump_toc(self, dump_path: Path) -> tuple[bool, int, str]:
        """Verify a PostgreSQL custom-format dump TOC using pg_restore --list."""
        local_pg_restore = shutil.which("pg_restore")
        if local_pg_restore:
            res = self.cmd.run([local_pg_restore, "--list", str(dump_path)])
        else:
            res = self.cmd.run(
                [
                    "docker",
                    "exec",
                    "-i",
                    self.env.common_pg_container,
                    "pg_restore",
                    "--list",
                ],
                stdin_path=dump_path,
            )
        if res.returncode != 0:
            return False, 0, res.stderr_text.strip() or f"exit code {res.returncode}"
        entries = sum(
            1
            for line in res.stdout_text.splitlines()
            if line.strip() and not line.lstrip().startswith(";")
        )
        return True, entries, f"{entries} TOC entries"

    def _restore_common_mirror(
        self,
        *,
        dump_path: Path,
        tables_meta: dict[str, Any],
        minio_tar_path: Path,
        minio_objects: list[dict[str, Any]],
        sync_minio: bool,
    ) -> dict[str, Any]:
        target_container = self.env.common_pg_container
        mirror_db = self.env.common_mirror_db
        tmp_db = f"{mirror_db}_tmp"
        old_db = f"{mirror_db}_old"

        assert_safe_mirror_target(
            target_container,
            mirror_db,
            self.env.common_minio_container,
            self.env.common_minio_endpoint,
            self.env.common_mirror_bucket,
            self.env,
        )

        # Recreate temp DB cleanly
        self._terminate_db_connections(target_container, tmp_db)
        self._exec_pg_write_sql(
            target_container,
            "postgres",
            f"DROP DATABASE IF EXISTS {quote_ident(tmp_db)};",
        )
        self._exec_pg_write_sql(
            target_container,
            "postgres",
            f"CREATE DATABASE {quote_ident(tmp_db)};",
        )

        try:
            # Ensure pgvector extension if available before restore
            self.cmd.run(
                [
                    "docker",
                    "exec",
                    target_container,
                    "psql",
                    "-U",
                    "postgres",
                    "-d",
                    tmp_db,
                    "-c",
                    "CREATE EXTENSION IF NOT EXISTS vector;",
                ]
            )
            # Real restore drill
            restore_res = self.cmd.run(
                [
                    "docker",
                    "exec",
                    "-i",
                    target_container,
                    "pg_restore",
                    "-U",
                    "postgres",
                    "-d",
                    tmp_db,
                    "--exit-on-error",
                    "--no-owner",
                    "--no-acl",
                ],
                stdin_path=dump_path,
            )
            if restore_res.returncode != 0:
                raise RuntimeError(
                    f"pg_restore into {tmp_db} failed: {restore_res.stderr_text.strip()}"
                )

            # Verify restored mirror metadata
            restored_fw, restored_counts, _ = self._capture_pg_metadata(
                target_container, tmp_db
            )
            src_fw = tables_meta.get("flywayVersion")
            if src_fw and restored_fw and src_fw != restored_fw:
                raise RuntimeError(
                    f"Restored flyway version mismatch: source={src_fw}, restored={restored_fw}"
                )

            # Atomic DB swap preserving previous mirror on failure
            self._atomic_swap_database(target_container, tmp_db, mirror_db, old_db)
        except Exception:
            self._terminate_db_connections(target_container, tmp_db)
            try:
                self._exec_pg_write_sql(
                    target_container,
                    "postgres",
                    f"DROP DATABASE IF EXISTS {quote_ident(tmp_db)};",
                )
            except Exception:
                pass
            raise

        synced_objects = 0
        if sync_minio:
            user, password = self._load_common_minio_creds()
            client = self.s3_factory(
                self.env.common_minio_endpoint, user, password, "us-east-1"
            )
            client.create_bucket_if_missing(self.env.common_mirror_bucket)
            sha_by_key = {item["key"]: item["sha256"] for item in minio_objects}
            expected_keys = set(sha_by_key.keys())

            with tarfile.open(minio_tar_path, mode="r:") as tf:
                for member in tf.getmembers():
                    if not member.isfile():
                        continue
                    fh = tf.extractfile(member)
                    if fh is None:
                        continue
                    sha_hex = sha_by_key.get(member.name)
                    if sha_hex is None:
                        data = fh.read()
                        sha_hex = hashlib.sha256(data).hexdigest()
                        client.put_object_bytes(
                            self.env.common_mirror_bucket, member.name, data
                        )
                    else:
                        client.put_object_stream(
                            self.env.common_mirror_bucket,
                            member.name,
                            fh,
                            member.size,
                            sha_hex,
                        )
                    synced_objects += 1

            existing = client.list_objects(self.env.common_mirror_bucket)
            for obj in existing:
                if obj.key not in expected_keys:
                    client.delete_object(self.env.common_mirror_bucket, obj.key)

        return {
            "target": "COMMON_MIRROR",
            "status": "SUCCESS",
            "destination": f"{target_container}/{mirror_db}",
            "snapshotStamp": tables_meta.get("snapshotStamp", ""),
            "bytesWritten": dump_path.stat().st_size,
            "verified": True,
            "sha256Summary": f"flyway={restored_fw or 'n/a'} tables={len(restored_counts)}",
            "prunedCount": 0,
            "message": (
                f"Restored & swapped {mirror_db}; synced {synced_objects} MinIO object(s)"
                if sync_minio
                else f"Restored & swapped {mirror_db} (MinIO sync disabled)"
            ),
        }

    def _terminate_db_connections(self, container: str, db: str) -> None:
        safe_literal = db.replace("'", "''")
        self._exec_pg_write_sql(
            container,
            "postgres",
            "SELECT pg_terminate_backend(pid) FROM pg_stat_activity "
            f"WHERE datname = '{safe_literal}' AND pid <> pg_backend_pid();",
        )

    def _database_exists(self, container: str, db: str) -> bool:
        safe_literal = db.replace("'", "''")
        out = self._exec_pg_readonly_query(
            container,
            "postgres",
            f"SELECT 1 FROM pg_database WHERE datname = '{safe_literal}';",
        )
        return out.strip() == "1"

    def _atomic_swap_database(
        self, container: str, tmp_db: str, live_db: str, old_db: str
    ) -> None:
        assert_safe_pg_target(
            container, live_db, self.env.prod_pg_container, self.env.prod_pg_db
        )
        self._terminate_db_connections(container, old_db)
        self._exec_pg_write_sql(
            container, "postgres", f"DROP DATABASE IF EXISTS {quote_ident(old_db)};"
        )

        had_live = self._database_exists(container, live_db)
        if had_live:
            self._terminate_db_connections(container, live_db)
            self._exec_pg_write_sql(
                container,
                "postgres",
                f"ALTER DATABASE {quote_ident(live_db)} RENAME TO {quote_ident(old_db)};",
            )
        try:
            self._terminate_db_connections(container, tmp_db)
            self._exec_pg_write_sql(
                container,
                "postgres",
                f"ALTER DATABASE {quote_ident(tmp_db)} RENAME TO {quote_ident(live_db)};",
            )
        except Exception:
            if had_live:
                try:
                    self._exec_pg_write_sql(
                        container,
                        "postgres",
                        f"ALTER DATABASE {quote_ident(old_db)} RENAME TO {quote_ident(live_db)};",
                    )
                except Exception:
                    pass
            raise

        if had_live:
            self._terminate_db_connections(container, old_db)
            self._exec_pg_write_sql(
                container,
                "postgres",
                f"DROP DATABASE IF EXISTS {quote_ident(old_db)};",
            )

    def _stage_and_promote_archive(
        self,
        *,
        target_name: str,
        parent_dir: Path,
        source_stage_dir: Path,
        stamp: str,
        run_id: str,
        keep_count: int,
    ) -> dict[str, Any]:
        parent_dir.mkdir(parents=True, exist_ok=True)
        tmp_dir = parent_dir / f".tmp-{stamp}-{run_id}"
        final_dir = parent_dir / stamp
        if final_dir.exists():
            raise RuntimeError(f"Snapshot directory already exists: {final_dir}")

        try:
            bytes_written = _copy_snapshot_files(source_stage_dir, tmp_dir)
            sums_digest = write_sha256sums(tmp_dir)

            # Read-back verification directly from destination drive
            sha_check = verify_sha256sums(tmp_dir)
            if not sha_check["valid"]:
                raise RuntimeError(
                    f"Read-back SHA256 verification failed on {tmp_dir}: {sha_check}"
                )
            dump_path = tmp_dir / "pg" / "my_workbench.dump"
            pg_ok, pg_entries, pg_msg = self._pg_toc_verifier(dump_path)
            if not pg_ok:
                raise RuntimeError(
                    f"pg_restore --list verification failed on {dump_path}: {pg_msg}"
                )

            fsync_tree(tmp_dir, call_os_sync=True)
            os.rename(tmp_dir, final_dir)
        except Exception:
            shutil.rmtree(tmp_dir, ignore_errors=True)
            raise

        pruned = 0
        if target_name == "WINDOWS_ARCHIVE" and keep_count > 0:
            pruned = prune_old_snapshots(parent_dir, keep_count)

        return {
            "target": target_name,
            "status": "SUCCESS",
            "destination": str(final_dir),
            "snapshotStamp": stamp,
            "bytesWritten": bytes_written,
            "verified": True,
            "sha256Summary": sums_digest,
            "prunedCount": pruned,
            "message": (
                f"Verified {sha_check['checkedFiles']} files & {pg_entries} PG TOC entries; "
                f"pruned {pruned} old snapshot(s)"
            ),
        }

    def _execute_backup_run(
        self,
        *,
        run: dict[str, Any],
        config: dict[str, Any],
        targets: list[str],
        stamp: str,
        win_path: str | None,
        rem_path: str | None,
        include_ai_memory: bool,
        win_keep_count: int | None = None,
    ) -> None:
        t_start = time.monotonic()
        tracker = _StepTracker(run, lambda: self._persist_run(run))
        staging_root = self.env.state_dir / "staging"
        staging_root.mkdir(parents=True, exist_ok=True)
        stage_dir = staging_root / f".tmp-{stamp}-{run['runId']}"
        stage_dir.mkdir(parents=True, exist_ok=True)

        try:
            # Step 1: PostgreSQL dump & metadata (T0)
            s_t = time.monotonic()
            step = tracker.start(
                "pg_capture",
                "PostgreSQL dump & metadata (T0)",
                f"Capturing read-only dump from {self.env.prod_pg_container}/{self.env.prod_pg_db}",
            )
            dump_path = stage_dir / "pg" / "my_workbench.dump"
            pg_bytes = self._capture_pg_dump(
                self.env.prod_pg_container, self.env.prod_pg_db, dump_path
            )
            fw_version, table_counts, active_file_paths = self._capture_pg_metadata(
                self.env.prod_pg_container, self.env.prod_pg_db
            )
            tables_meta = {
                "sourceDb": self.env.prod_pg_db,
                "snapshotStamp": stamp,
                "flywayVersion": fw_version,
                "tableCounts": table_counts,
                "activeFilePathsCount": len(active_file_paths)
                if active_file_paths is not None
                else 0,
                "capturedAt": utc_now_iso(),
            }
            (stage_dir / "pg" / "tables.json").write_text(
                json.dumps(tables_meta, ensure_ascii=False, indent=2),
                encoding="utf-8",
            )
            run["pgDumpBytes"] = pg_bytes
            run["sourceFlywayVersion"] = fw_version
            tracker.finish(
                step,
                "SUCCESS",
                f"Captured {pg_bytes} bytes, flyway={fw_version or 'n/a'}",
                s_t,
            )

            # Step 2: MinIO S3 streaming snapshot (T1 >= T0)
            s_t = time.monotonic()
            step = tracker.start(
                "minio_capture",
                "MinIO S3 snapshot (T1)",
                f"Streaming bucket '{self.env.prod_minio_bucket}' from {self.env.prod_minio_endpoint}",
            )
            prod_user, prod_pass = self._load_prod_minio_creds()
            minio_tar_path = stage_dir / "minio" / "my-workbench.tar"
            minio_objects_path = stage_dir / "minio" / "objects.json"
            minio_objects, minio_total_bytes = self._capture_minio_tar(
                self.env.prod_minio_endpoint,
                self.env.prod_minio_bucket,
                prod_user,
                prod_pass,
                minio_tar_path,
                minio_objects_path,
            )
            run["minioObjectCount"] = len(minio_objects)
            run["minioTotalBytes"] = minio_total_bytes
            tracker.finish(
                step,
                "SUCCESS",
                f"Captured {len(minio_objects)} object(s), {minio_total_bytes} bytes",
                s_t,
            )

            # Step 3: Cross-store audit
            s_t = time.monotonic()
            step = tracker.start("cross_store_check", "Cross-store audit")
            minio_keys = {item["key"] for item in minio_objects}
            cross_check = evaluate_cross_store_check(active_file_paths, minio_keys)
            run["crossStoreCheck"] = cross_check
            if not cross_check["passed"]:
                tracker.finish(step, "FAILED", cross_check["message"], s_t)
                raise RuntimeError(cross_check["message"])
            tracker.finish(step, "SUCCESS", cross_check["message"], s_t)

            # Step 4: Optional AI memory capture
            ai_included = False
            ai_file_count = 0
            ai_total_bytes = 0
            if include_ai_memory:
                s_t = time.monotonic()
                step = tracker.start("ai_memory_capture", "AI memory snapshot")
                ai_included, ai_file_count, ai_total_bytes, warn_msg = (
                    self._capture_ai_memory(
                        self.env.prod_workbench_container,
                        self.env.prod_ai_memory_path,
                        stage_dir / "ai-memory",
                    )
                )
                run["aiMemoryFileCount"] = ai_file_count
                run["aiMemoryTotalBytes"] = ai_total_bytes
                if warn_msg:
                    run["recoveryReminders"].append(warn_msg)
                    tracker.finish(step, "SKIPPED", warn_msg, s_t)
                else:
                    tracker.finish(
                        step,
                        "SUCCESS",
                        f"Captured {ai_file_count} file(s), {ai_total_bytes} bytes",
                        s_t,
                    )

            # Step 5: Write manifest.json and SHA256SUMS
            manifest = {
                "runId": run["runId"],
                "snapshotStamp": stamp,
                "createdAt": utc_now_iso(),
                "sourceDb": self.env.prod_pg_db,
                "sourceFlywayVersion": fw_version,
                "pgDumpBytes": pg_bytes,
                "minioBucket": self.env.prod_minio_bucket,
                "minioObjectCount": len(minio_objects),
                "minioTotalBytes": minio_total_bytes,
                "aiMemoryIncluded": ai_included,
                "aiMemoryFileCount": ai_file_count,
                "aiMemoryTotalBytes": ai_total_bytes,
                "crossStoreCheck": cross_check,
                "recoveryReminders": list(run["recoveryReminders"]),
                "manualRestoreHint": (
                    "Verify with 'sha256sum -c SHA256SUMS'. Restore pg/my_workbench.dump via "
                    "pg_restore --no-owner --no-acl into target DB, extract minio/my-workbench.tar "
                    "into target MinIO bucket, and see docs/runbook-backup.md."
                ),
            }
            (stage_dir / "manifest.json").write_text(
                json.dumps(manifest, ensure_ascii=False, indent=2),
                encoding="utf-8",
            )
            write_sha256sums(stage_dir)

            # Step 6: Execute requested targets
            for target in targets:
                s_t = time.monotonic()
                step = tracker.start(f"target_{target.lower()}", f"Write target {target}")
                try:
                    if target == "COMMON_MIRROR":
                        t_res = self._restore_common_mirror(
                            dump_path=dump_path,
                            tables_meta=tables_meta,
                            minio_tar_path=minio_tar_path,
                            minio_objects=minio_objects,
                            sync_minio=bool(config.get("commonMirrorSyncMinio", True)),
                        )
                    elif target == "WINDOWS_ARCHIVE":
                        assert win_path is not None
                        effective_keep = (
                            int(config.get("windowsArchiveKeepCount", 14))
                            if win_keep_count is None
                            else int(win_keep_count)
                        )
                        t_res = self._stage_and_promote_archive(
                            target_name="WINDOWS_ARCHIVE",
                            parent_dir=Path(win_path),
                            source_stage_dir=stage_dir,
                            stamp=stamp,
                            run_id=run["runId"],
                            keep_count=effective_keep,
                        )
                    elif target == "REMOVABLE_MEDIA":
                        assert rem_path is not None
                        t_res = self._stage_and_promote_archive(
                            target_name="REMOVABLE_MEDIA",
                            parent_dir=Path(rem_path),
                            source_stage_dir=stage_dir,
                            stamp=stamp,
                            run_id=run["runId"],
                            keep_count=0,
                        )
                    else:
                        raise ValidationError(f"Unsupported target: {target}")
                    run["targetResults"].append(t_res)
                    tracker.finish(step, "SUCCESS", t_res["message"], s_t)
                except Exception as exc:
                    run["targetResults"].append(
                        {
                            "target": target,
                            "status": "FAILED",
                            "destination": (
                                win_path
                                if target == "WINDOWS_ARCHIVE"
                                else rem_path
                                if target == "REMOVABLE_MEDIA"
                                else f"{self.env.common_pg_container}/{self.env.common_mirror_db}"
                            ),
                            "snapshotStamp": stamp,
                            "bytesWritten": 0,
                            "verified": False,
                            "sha256Summary": "",
                            "prunedCount": 0,
                            "message": str(exc),
                        }
                    )
                    tracker.finish(step, "FAILED", str(exc), s_t)
                    raise

            run["status"] = "SUCCESS"
        except Exception as exc:
            run["status"] = "FAILED"
            run["errorMessage"] = str(exc)
            logger.exception("Backup run %s failed", run["runId"])
        finally:
            shutil.rmtree(stage_dir, ignore_errors=True)
            run["finishedAt"] = utc_now_iso()
            run["durationMs"] = int((time.monotonic() - t_start) * 1000)
            self._persist_run(run)

    def _execute_dev_refresh(self, *, run: dict[str, Any], sync_minio: bool) -> None:
        t_start = time.monotonic()
        tracker = _StepTracker(run, lambda: self._persist_run(run))
        container = self.env.common_pg_container
        mirror_db = self.env.common_mirror_db
        dev_db = self.env.common_dev_db
        tmp_db = f"{dev_db}_refresh_tmp"
        old_db = f"{dev_db}_old"

        try:
            assert_safe_dev_refresh_target(
                container,
                dev_db,
                self.env.common_minio_container,
                self.env.common_minio_endpoint,
                self.env.common_dev_bucket,
                self.env,
            )

            s_t = time.monotonic()
            step = tracker.start("clone_mirror", "Clone common mirror to temp dev DB")
            if not self._database_exists(container, mirror_db):
                raise RuntimeError(
                    f"Mirror database '{mirror_db}' does not exist; run COMMON_MIRROR backup first"
                )
            self._terminate_db_connections(container, tmp_db)
            self._exec_pg_write_sql(
                container, "postgres", f"DROP DATABASE IF EXISTS {quote_ident(tmp_db)};"
            )
            self._terminate_db_connections(container, mirror_db)
            self._exec_pg_write_sql(
                container,
                "postgres",
                f"CREATE DATABASE {quote_ident(tmp_db)} WITH TEMPLATE {quote_ident(mirror_db)};",
            )
            tracker.finish(step, "SUCCESS", f"Cloned {mirror_db} -> {tmp_db}", s_t)

            try:
                # Remap infra_file_config (storage=20) to local MinIO
                s_t = time.monotonic()
                step = tracker.start("remap_minio_config", "Remap infra_file_config to local MinIO")
                user, password = self._load_common_minio_creds()
                rows_raw = self._exec_pg_readonly_query(
                    container,
                    tmp_db,
                    "SELECT id, config FROM infra_file_config WHERE storage = 20 AND deleted = 0 ORDER BY master DESC, id ASC;",
                )
                remapped = 0
                for line in rows_raw.splitlines():
                    if not line or "|" not in line:
                        continue
                    row_id, existing_cfg = line.split("|", 1)
                    row_id = row_id.strip()
                    new_cfg = _build_dev_s3_config_json(
                        existing_cfg,
                        self.env.common_minio_endpoint,
                        self.env.common_dev_bucket,
                        user,
                        password,
                    )
                    escaped_cfg = new_cfg.replace("'", "''")
                    self._exec_pg_write_sql(
                        container,
                        tmp_db,
                        f"UPDATE infra_file_config SET config = '{escaped_cfg}' WHERE id = {int(row_id)};",
                    )
                    remapped += 1
                tracker.finish(step, "SUCCESS", f"Remapped {remapped} S3 config row(s)", s_t)

                # Atomic swap tmp -> dev
                s_t = time.monotonic()
                step = tracker.start("swap_dev_db", "Atomic swap dev database")
                self._atomic_swap_database(container, tmp_db, dev_db, old_db)
                tracker.finish(step, "SUCCESS", f"Swapped {tmp_db} -> {dev_db}", s_t)
            except Exception:
                self._terminate_db_connections(container, tmp_db)
                try:
                    self._exec_pg_write_sql(
                        container,
                        "postgres",
                        f"DROP DATABASE IF EXISTS {quote_ident(tmp_db)};",
                    )
                except Exception:
                    pass
                raise

            synced_count = 0
            if sync_minio:
                s_t = time.monotonic()
                step = tracker.start("sync_dev_minio", "Mirror MinIO bucket to dev bucket")
                user, password = self._load_common_minio_creds()
                client = self.s3_factory(
                    self.env.common_minio_endpoint, user, password, "us-east-1"
                )
                client.create_bucket_if_missing(self.env.common_dev_bucket)
                src_objs = client.list_objects(self.env.common_mirror_bucket)
                src_keys = {o.key for o in src_objs}
                for obj in src_objs:
                    data = client.get_object_bytes(
                        self.env.common_mirror_bucket, obj.key
                    )
                    client.put_object_bytes(self.env.common_dev_bucket, obj.key, data)
                    synced_count += 1
                dst_objs = client.list_objects(self.env.common_dev_bucket)
                for obj in dst_objs:
                    if obj.key not in src_keys:
                        client.delete_object(self.env.common_dev_bucket, obj.key)
                tracker.finish(
                    step,
                    "SUCCESS",
                    f"Synced {synced_count} object(s) to {self.env.common_dev_bucket}",
                    s_t,
                )

            # Clear Redis file_config* keys
            s_t = time.monotonic()
            step = tracker.start("clear_redis_cache", "Clear Redis file_config* cache")
            redis_res = self.cmd.run(
                [
                    "docker",
                    "exec",
                    self.env.common_redis_container,
                    "sh",
                    "-c",
                    "redis-cli --scan --pattern 'file_config*' | xargs -r redis-cli del",
                ]
            )
            if redis_res.returncode != 0:
                raise RuntimeError(
                    f"Redis cache clear failed: {redis_res.stderr_text.strip()}"
                )
            tracker.finish(step, "SUCCESS", "Cleared file_config* keys", s_t)

            run["recoveryReminders"].append(DEV_REFRESH_RESTART_REMINDER)
            run["targetResults"].append(
                {
                    "target": "DEV_REFRESH",
                    "status": "SUCCESS",
                    "destination": f"{container}/{dev_db}",
                    "snapshotStamp": run["snapshotStamp"],
                    "bytesWritten": 0,
                    "verified": True,
                    "sha256Summary": f"minioSynced={synced_count}",
                    "prunedCount": 0,
                    "message": DEV_REFRESH_RESTART_REMINDER,
                }
            )
            run["status"] = "SUCCESS"
        except Exception as exc:
            run["status"] = "FAILED"
            run["errorMessage"] = str(exc)
            logger.exception("Dev refresh %s failed", run["runId"])
        finally:
            run["finishedAt"] = utc_now_iso()
            run["durationMs"] = int((time.monotonic() - t_start) * 1000)
            self._persist_run(run)

    def query_common_mirror_info(self) -> dict[str, Any]:
        """Return CommonMirrorInfo summary without raising if common stack is unreachable."""
        info: dict[str, Any] = {
            "exists": False,
            "databaseName": self.env.common_mirror_db,
            "bucketName": self.env.common_mirror_bucket,
            "flywayVersion": None,
            "lastSyncedAt": None,
            "tableCount": 0,
            "activeFileCount": 0,
            "minioObjectCount": 0,
        }
        last_success = self.store.get_last_success_run(run_type="BACKUP")
        if last_success and "COMMON_MIRROR" in (last_success.get("targets") or []):
            info["lastSyncedAt"] = last_success.get("finishedAt")
        try:
            exists = self._database_exists(
                self.env.common_pg_container, self.env.common_mirror_db
            )
            info["exists"] = exists
            if exists:
                fw, table_counts, active_paths = self._capture_pg_metadata(
                    self.env.common_pg_container, self.env.common_mirror_db
                )
                info["flywayVersion"] = fw
                info["tableCount"] = len(table_counts)
                info["activeFileCount"] = (
                    len(active_paths) if active_paths is not None else 0
                )
        except Exception:
            pass
        try:
            user, password = self._load_common_minio_creds()
            client = self.s3_factory(
                self.env.common_minio_endpoint, user, password, "us-east-1"
            )
            if client.head_bucket(self.env.common_mirror_bucket):
                info["minioObjectCount"] = len(
                    client.list_objects(self.env.common_mirror_bucket)
                )
        except Exception:
            pass
        return info
