"""Snapshot SHA256SUMS, read-back verification, fsync, and retention pruning."""

from __future__ import annotations

import hashlib
import os
import re
import shutil
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable

from .drives import validate_snapshot_path

SNAPSHOT_STAMP_RE = re.compile(r"^\d{8}-\d{6}$")
_SHA_LINE_RE = re.compile(r"^([0-9a-fA-F]{64})  (.+)$")
_CHUNK_SIZE = 1024 * 1024  # 1 MiB


def utc_now_iso() -> str:
    return datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")


def is_valid_snapshot_stamp(name: str) -> bool:
    return bool(SNAPSHOT_STAMP_RE.match(name))


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as fh:
        while True:
            chunk = fh.read(_CHUNK_SIZE)
            if not chunk:
                break
            digest.update(chunk)
    return digest.hexdigest()


def fsync_file(path: Path) -> None:
    try:
        with open(path, "rb") as fh:
            os.fsync(fh.fileno())
    except OSError:
        # Some virtual/9p mounts reject fsync on read-only fd; fallback to O_RDWR.
        try:
            fd = os.open(str(path), os.O_RDWR)
            try:
                os.fsync(fd)
            finally:
                os.close(fd)
        except OSError:
            pass


def fsync_dir(path: Path) -> None:
    try:
        fd = os.open(str(path), os.O_RDONLY)
        try:
            os.fsync(fd)
        finally:
            os.close(fd)
    except OSError:
        pass


def fsync_tree(root: Path, call_os_sync: bool = True) -> None:
    """Fsync all files and directories under root, then optionally os.sync()."""
    if not root.exists():
        return
    for dirpath, dirnames, filenames in os.walk(root, topdown=False):
        dp = Path(dirpath)
        for fname in filenames:
            fsync_file(dp / fname)
        for dname in dirnames:
            fsync_dir(dp / dname)
        fsync_dir(dp)
    if call_os_sync:
        try:
            os.sync()
        except OSError:
            pass


def write_sha256sums(snapshot_dir: Path) -> str:
    """Write GNU sha256sum-compatible SHA256SUMS covering every file except itself.

    Returns the SHA-256 digest of the generated SHA256SUMS file.
    """
    snapshot_dir = Path(snapshot_dir)
    entries: list[tuple[str, str]] = []
    for root, _, files in os.walk(snapshot_dir):
        root_p = Path(root)
        for fname in files:
            full = root_p / fname
            rel = full.relative_to(snapshot_dir).as_posix()
            if rel == "SHA256SUMS":
                continue
            entries.append((rel, sha256_file(full)))
    entries.sort(key=lambda item: item[0])

    sums_path = snapshot_dir / "SHA256SUMS"
    content = "".join(f"{digest}  {rel}\n" for rel, digest in entries).encode("utf-8")
    with open(sums_path, "wb") as fh:
        fh.write(content)
        fh.flush()
        try:
            os.fsync(fh.fileno())
        except OSError:
            pass
    return hashlib.sha256(content).hexdigest()


def verify_sha256sums(snapshot_dir: Path) -> dict[str, Any]:
    """Re-read every file listed in SHA256SUMS from disk and verify SHA-256 digests."""
    snapshot_dir = Path(snapshot_dir)
    sums_path = snapshot_dir / "SHA256SUMS"
    if not sums_path.is_file():
        return {
            "valid": False,
            "checkedFiles": 0,
            "mismatchedFiles": [],
            "missingFiles": ["SHA256SUMS"],
        }

    checked = 0
    mismatched: list[str] = []
    missing: list[str] = []
    resolved_base = snapshot_dir.resolve()

    for raw_line in sums_path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip("\r\n")
        if not line:
            continue
        m = _SHA_LINE_RE.match(line)
        if not m:
            mismatched.append(f"<malformed:{line[:64]}>")
            continue
        expected_hex = m.group(1).lower()
        rel_path = m.group(2)
        if rel_path.startswith("/") or ".." in rel_path.split("/"):
            mismatched.append(rel_path)
            continue
        target = (snapshot_dir / rel_path).resolve()
        try:
            target.relative_to(resolved_base)
        except ValueError:
            mismatched.append(rel_path)
            continue
        checked += 1
        if not target.is_file():
            missing.append(rel_path)
            continue
        actual_hex = sha256_file(target)
        if actual_hex != expected_hex:
            mismatched.append(rel_path)

    return {
        "valid": checked > 0 and not mismatched and not missing,
        "checkedFiles": checked,
        "mismatchedFiles": mismatched,
        "missingFiles": missing,
    }


def prune_old_snapshots(parent_dir: Path, keep_count: int) -> int:
    """Keep the newest `keep_count` directories strictly matching YYYYMMDD-HHMMSS.

    Non-timestamp directories, regular files, and .tmp-* dirs are never touched.
    """
    if keep_count <= 0:
        return 0
    parent_dir = Path(parent_dir)
    if not parent_dir.is_dir():
        return 0

    candidates = sorted(
        (
            entry
            for entry in parent_dir.iterdir()
            if entry.is_dir() and not entry.is_symlink() and is_valid_snapshot_stamp(entry.name)
        ),
        key=lambda p: p.name,
        reverse=True,
    )
    pruned = 0
    for stale_dir in candidates[keep_count:]:
        shutil.rmtree(stale_dir)
        pruned += 1
    return pruned


PgTocVerifier = Callable[[Path], tuple[bool, int, str]]


def verify_snapshot(
    snapshot_path: str,
    pg_toc_verifier: PgTocVerifier,
    extra_allowed_roots: tuple[str, ...] = (),
) -> dict[str, Any]:
    """Perform standalone integrity verification on a snapshot directory."""
    verified_at = utc_now_iso()
    validated = validate_snapshot_path(
        snapshot_path, extra_allowed_roots=extra_allowed_roots
    )
    snap_dir = Path(validated)
    if not snap_dir.is_dir():
        return {
            "valid": False,
            "snapshotPath": validated,
            "checkedFiles": 0,
            "mismatchedFiles": [],
            "missingFiles": [],
            "pgTocValid": False,
            "pgTocEntries": 0,
            "message": f"Snapshot directory does not exist: {validated}",
            "verifiedAt": verified_at,
        }

    sha_res = verify_sha256sums(snap_dir)
    dump_path = snap_dir / "pg" / "my_workbench.dump"
    if not dump_path.is_file():
        pg_ok, pg_entries, pg_msg = False, 0, "pg/my_workbench.dump is missing"
    else:
        pg_ok, pg_entries, pg_msg = pg_toc_verifier(dump_path)

    valid = bool(sha_res["valid"] and pg_ok)
    parts: list[str] = []
    if sha_res["valid"]:
        parts.append(f"SHA256SUMS OK ({sha_res['checkedFiles']} files)")
    else:
        if sha_res["missingFiles"]:
            parts.append(f"Missing files: {', '.join(sha_res['missingFiles'])}")
        if sha_res["mismatchedFiles"]:
            parts.append(f"Mismatched files: {', '.join(sha_res['mismatchedFiles'])}")
    if pg_ok:
        parts.append(f"pg_restore TOC OK ({pg_entries} entries)")
    else:
        parts.append(f"pg_restore TOC FAILED: {pg_msg}")

    return {
        "valid": valid,
        "snapshotPath": validated,
        "checkedFiles": sha_res["checkedFiles"],
        "mismatchedFiles": sha_res["mismatchedFiles"],
        "missingFiles": sha_res["missingFiles"],
        "pgTocValid": pg_ok,
        "pgTocEntries": pg_entries,
        "message": "; ".join(parts),
        "verifiedAt": verified_at,
    }
