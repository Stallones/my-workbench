#!/usr/bin/env python3
"""Generate deterministic PNG fixtures for fake-provider scenarios using stdlib only."""

from __future__ import annotations

import hashlib
import json
import struct
import zlib
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
SCENARIOS_PATH = BASE_DIR / "scenarios.json"
FIXTURES_DIR = BASE_DIR / "fixtures"

PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
TEXT_CHUNK_KEYWORD = b"erp-fixture-name"


def _png_chunk(chunk_type: bytes, data: bytes) -> bytes:
    length = struct.pack(">I", len(data))
    crc = struct.pack(">I", zlib.crc32(chunk_type + data) & 0xFFFFFFFF)
    return length + chunk_type + data + crc


def build_fixture_png(stem: str, width: int = 320, height: int = 120) -> bytes:
    """Create a valid RGB PNG containing a deterministic stripe and tEXt fixture tag."""
    digest = hashlib.sha256(stem.encode("utf-8")).digest()
    bg_r = 40 + (digest[0] % 160)
    bg_g = 40 + (digest[1] % 160)
    bg_b = 40 + (digest[2] % 160)
    stripe_r = (bg_r + 97) % 256
    stripe_g = (bg_g + 131) % 256
    stripe_b = (bg_b + 173) % 256

    raw_rows = bytearray()
    bg_pixel = bytes((bg_r, bg_g, bg_b))
    stripe_pixel = bytes((stripe_r, stripe_g, stripe_b))

    for y in range(height):
        raw_rows.append(0)  # filter type None
        band_start = (y * 2 + digest[3]) % width
        for x in range(width):
            if abs(x - band_start) < 28 or (y < 12 and x % 8 < 4):
                raw_rows.extend(stripe_pixel)
            else:
                raw_rows.extend(bg_pixel)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    text_data = TEXT_CHUNK_KEYWORD + b"\x00" + f"{stem}.png".encode("utf-8")
    idat = zlib.compress(bytes(raw_rows), level=6)

    return b"".join([
        PNG_SIGNATURE,
        _png_chunk(b"IHDR", ihdr),
        _png_chunk(b"tEXt", text_data),
        _png_chunk(b"IDAT", idat),
        _png_chunk(b"IEND", b""),
    ])


def generate_all(scenarios_path: Path = SCENARIOS_PATH, fixtures_dir: Path = FIXTURES_DIR) -> list[dict[str, str]]:
    scenarios = json.loads(scenarios_path.read_text(encoding="utf-8"))
    fixtures_dir.mkdir(parents=True, exist_ok=True)
    generated: list[dict[str, str]] = []
    for stem in scenarios:
        png_bytes = build_fixture_png(stem)
        out_path = fixtures_dir / f"{stem}.png"
        out_path.write_bytes(png_bytes)
        sha256 = hashlib.sha256(png_bytes).hexdigest()
        generated.append({
            "scenario": stem,
            "filename": out_path.name,
            "path": str(out_path),
            "bytes": str(len(png_bytes)),
            "sha256": sha256,
        })
    return generated


def main() -> None:
    items = generate_all()
    print(f"Generated {len(items)} PNG fixtures in {FIXTURES_DIR}:")
    for item in items:
        print(f"  - {item['filename']} ({item['bytes']} bytes, sha256={item['sha256'][:16]}...)")


if __name__ == "__main__":
    main()
