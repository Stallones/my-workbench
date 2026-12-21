"""WSL drive discovery and strict path normalization / traversal guards."""

from __future__ import annotations

import os
import re
import secrets
from pathlib import Path
from typing import Any

_WINDOWS_DRIVE_RE = re.compile(r"^([A-Za-z]):[\\/](.*)$")
_WINDOWS_DRIVE_BARE_RE = re.compile(r"^([A-Za-z]):$")
_WSL_DRIVE_ROOT_RE = re.compile(r"^/mnt/([a-z])$")
_WSL_DRIVE_PATH_RE = re.compile(r"^/mnt/([a-z])(?:/(.*))?$")
_OCTAL_ESCAPE_RE = re.compile(r"\\([0-7]{3})")
_SKIP_MOUNTS = frozenset({"/mnt/wsl", "/mnt/wslg"})


def _check_no_control_chars(raw: str, label: str = "path") -> None:
    if not raw or not isinstance(raw, str):
        raise ValueError(f"{label} must not be empty")
    if any(ord(ch) < 32 or ord(ch) == 127 for ch in raw):
        raise ValueError(f"{label} contains null or control characters")


def normalize_windows_or_wsl_path(raw: str) -> str:
    """Convert Windows drive path (e.g. D:\\foo\\bar) or WSL /mnt/d/foo/bar to POSIX path."""
    _check_no_control_chars(raw, "path")
    cleaned = raw.strip()
    if not cleaned:
        raise ValueError("path must not be empty")
    if cleaned.startswith("\\\\") or cleaned.startswith("//"):
        raise ValueError("UNC network paths are not allowed")

    m_bare = _WINDOWS_DRIVE_BARE_RE.match(cleaned)
    if m_bare:
        return f"/mnt/{m_bare.group(1).lower()}"

    m_win = _WINDOWS_DRIVE_RE.match(cleaned)
    if m_win:
        letter = m_win.group(1).lower()
        rest = m_win.group(2).replace("\\", "/")
        parts = [p for p in rest.split("/") if p]
        if any(p == ".." for p in parts):
            raise ValueError("path traversal ('..') is not allowed")
        parts = [p for p in parts if p != "."]
        return f"/mnt/{letter}/" + "/".join(parts) if parts else f"/mnt/{letter}"

    if "\\" in cleaned:
        raise ValueError("backslash path must include a Windows drive letter (e.g. D:\\...)")

    if not cleaned.startswith("/"):
        raise ValueError("path must be absolute (Windows drive or WSL /mnt/<letter>/...)")

    raw_parts = [p for p in cleaned.split("/") if p]
    if any(p == ".." for p in raw_parts):
        raise ValueError("path traversal ('..') is not allowed")
    parts = [p for p in raw_parts if p != "."]
    return "/" + "/".join(parts)


def is_system_drive_path(path: str) -> bool:
    """Return True when normalized path points to Windows system drive C:."""
    norm = path.rstrip("/")
    return norm == "/mnt/c" or norm.startswith("/mnt/c/")


def _is_within_root(candidate: str, root: str) -> bool:
    norm_root = root.rstrip("/") or "/"
    if norm_root == "/":
        return False
    return candidate == norm_root or candidate.startswith(norm_root + "/")


def _is_strict_subdir_of_root(candidate: str, root: str) -> bool:
    norm_root = root.rstrip("/")
    return candidate.startswith(norm_root + "/") and len(candidate) > len(norm_root) + 1


def validate_archive_target_path(
    raw: str,
    extra_allowed_roots: tuple[str, ...] = (),
) -> str:
    """Validate an archive directory path (must be a subdir under /mnt/<letter>/ or extra root)."""
    normalized = normalize_windows_or_wsl_path(raw)
    if normalized in ("/", "/mnt"):
        raise ValueError("root paths '/' and '/mnt' are not allowed")

    m_wsl = _WSL_DRIVE_PATH_RE.match(normalized)
    if m_wsl:
        letter = m_wsl.group(1)
        rest = m_wsl.group(2)
        if not rest:
            raise ValueError(
                f"archive path must specify a subdirectory under /mnt/{letter}/"
            )
        real = os.path.realpath(normalized)
        drive_root = f"/mnt/{letter}"
        if not _is_strict_subdir_of_root(real, drive_root):
            raise ValueError(
                f"resolved path '{real}' escapes allowed drive root '{drive_root}'"
            )
        return normalized

    real = os.path.realpath(normalized)
    for root in extra_allowed_roots:
        real_root = os.path.realpath(root)
        if _is_within_root(real, real_root) and _is_strict_subdir_of_root(real, real_root):
            return real

    raise ValueError(
        f"path '{raw}' is not allowed; must be a subdirectory under /mnt/<a-z>/"
    )


def validate_snapshot_path(
    raw: str,
    extra_allowed_roots: tuple[str, ...] = (),
) -> str:
    """Validate a snapshot directory path for standalone integrity verification."""
    return validate_archive_target_path(raw, extra_allowed_roots=extra_allowed_roots)


def validate_removable_target(
    mount_path: str,
    subdir: str,
    extra_allowed_roots: tuple[str, ...] = (),
) -> str:
    """Validate a removable drive mountPath + safe relative subdir and return full path."""
    _check_no_control_chars(mount_path, "removableMountPath")
    _check_no_control_chars(subdir, "removableSubdir")

    clean_mount = normalize_windows_or_wsl_path(mount_path).rstrip("/")
    clean_sub = subdir.strip().replace("\\", "/")
    if clean_sub.startswith("/"):
        raise ValueError("removableSubdir must be a relative path")
    sub_parts = [p for p in clean_sub.split("/") if p]
    if not sub_parts or any(p in (".", "..") for p in sub_parts):
        raise ValueError("removableSubdir must be a safe relative subdirectory name")

    m_root = _WSL_DRIVE_ROOT_RE.match(clean_mount)
    if m_root:
        target = f"{clean_mount}/" + "/".join(sub_parts)
        return validate_archive_target_path(target, extra_allowed_roots=extra_allowed_roots)

    real_mount = os.path.realpath(clean_mount)
    for root in extra_allowed_roots:
        real_root = os.path.realpath(root)
        if _is_within_root(real_mount, real_root):
            target = os.path.join(real_mount, *sub_parts)
            return validate_archive_target_path(target, extra_allowed_roots=extra_allowed_roots)

    raise ValueError(
        f"removableMountPath '{mount_path}' must be a mounted drive root like /mnt/e"
    )


def _unescape_mount_field(value: str) -> str:
    return _OCTAL_ESCAPE_RE.sub(lambda m: chr(int(m.group(1), 8)), value)


def _probe_writable(mount_path: str) -> bool:
    probe = Path(mount_path) / f".workbench-backup-probe-{os.getpid()}-{secrets.token_hex(4)}"
    try:
        with open(probe, "wb") as fh:
            fh.write(b"ok")
        probe.unlink(missing_ok=True)
        return True
    except OSError:
        try:
            probe.unlink(missing_ok=True)
        except OSError:
            pass
        return False


def list_drives(mounts_path: str = "/proc/mounts") -> list[dict[str, Any]]:
    """Scan /proc/mounts for Windows drives mounted at /mnt/<a-z>."""
    p = Path(mounts_path)
    if not p.is_file():
        return []

    found: dict[str, tuple[str, str]] = {}
    for line in p.read_text(encoding="utf-8", errors="replace").splitlines():
        parts = line.split()
        if len(parts) < 3:
            continue
        source = _unescape_mount_field(parts[0])
        mount_point = _unescape_mount_field(parts[1]).rstrip("/")
        fs_type = parts[2]
        if mount_point in _SKIP_MOUNTS:
            continue
        m = _WSL_DRIVE_ROOT_RE.match(mount_point)
        if not m:
            continue
        letter = m.group(1)
        found[letter] = (source, fs_type)

    drives: list[dict[str, Any]] = []
    for letter in sorted(found):
        source, fs_type = found[letter]
        mount_path = f"/mnt/{letter}"
        total_bytes = 0
        free_bytes = 0
        try:
            st = os.statvfs(mount_path)
            total_bytes = st.f_frsize * st.f_blocks
            free_bytes = st.f_frsize * st.f_bavail
        except OSError:
            pass
        writable = _probe_writable(mount_path)
        label = source if source and source != "none" else f"{letter.upper()}:"
        drives.append(
            {
                "letter": letter.upper(),
                "mountPath": mount_path,
                "windowsPath": f"{letter.upper()}:\\",
                "fsType": fs_type,
                "totalBytes": total_bytes,
                "freeBytes": free_bytes,
                "writable": writable,
                "systemDrive": letter == "c",
                "label": label,
            }
        )
    return drives
