#!/usr/bin/env python3
"""Idempotent importer for CNAPS bank branches (samelabs/cnaps SQLite) into PostgreSQL.

Usage examples:
  # Dry-run Hubei scope against a local cnaps.db
  python3 deploy/scripts/import-cnaps-bank-branch.py --sqlite /path/to/cnaps.db --scope hubei --dry-run

  # Import into Docker PostgreSQL container (idempotent UPSERT + deactivate disappeared codes)
  python3 deploy/scripts/import-cnaps-bank-branch.py --sqlite /path/to/cnaps.db --scope hubei \
    --container postgresql --db my-workbench --user postgres --schema public

  # Download latest cnaps.db automatically if missing
  python3 deploy/scripts/import-cnaps-bank-branch.py --sqlite /tmp/cnaps.db --download --scope hubei
"""

from __future__ import annotations

import argparse
import csv
import io
import os
import re
import sqlite3
import subprocess
import sys
import urllib.request
from collections import Counter
from typing import Dict, Iterable, List, Optional, Tuple

DEFAULT_CNAPS_URL = "https://raw.githubusercontent.com/samelabs/cnaps/master/cnaps.db"

# Non-commercial-bank clearing, treasury, corporate finance & payment institution codes
EXCLUDED_BANK_CODES = frozenset({"001", "011", "907", "991"})

# Exact 76 Hubei PBOC 4-digit region codes -> prefecture-level city / direct city / forestry district
# Verified against samelabs/cnaps cnaps.db (2026-02-05).
# Note:
#   - 5367 (阳新县) belongs to 黄石市, NOT 咸宁市
#   - 5354 (广水市) belongs to 随州市, NOT 孝感市
#   - 5381/5382/5383 (钟祥/京山/沙洋) belong to 荆门市
#   - 5410..5418 belong to 恩施土家族苗族自治州
HUBEI_REGION_TO_CITY: Dict[str, str] = {
    # 武汉市 (1)
    "5210": "武汉市",
    # 黄石市 (3)
    "5220": "黄石市",
    "5221": "黄石市",
    "5367": "黄石市",
    # 十堰市 (7)
    "5230": "十堰市",
    "5391": "十堰市",
    "5392": "十堰市",
    "5393": "十堰市",
    "5394": "十堰市",
    "5395": "十堰市",
    "5396": "十堰市",
    # 宜昌市 (10)
    "5260": "宜昌市",
    "5261": "宜昌市",
    "5262": "宜昌市",
    "5263": "宜昌市",
    "5264": "宜昌市",
    "5265": "宜昌市",
    "5266": "宜昌市",
    "5267": "宜昌市",
    "5268": "宜昌市",
    "5269": "宜昌市",
    # 襄阳市 (7)
    "5280": "襄阳市",
    "5282": "襄阳市",
    "5283": "襄阳市",
    "5284": "襄阳市",
    "5285": "襄阳市",
    "5287": "襄阳市",
    "5288": "襄阳市",
    # 随州市 (2)
    "5286": "随州市",
    "5354": "随州市",
    # 鄂州市 (1)
    "5310": "鄂州市",
    # 神农架林区 (1)
    "5311": "神农架林区",
    # 荆门市 (4)
    "5320": "荆门市",
    "5381": "荆门市",
    "5382": "荆门市",
    "5383": "荆门市",
    # 黄冈市 (10)
    "5330": "黄冈市",
    "5331": "黄冈市",
    "5332": "黄冈市",
    "5333": "黄冈市",
    "5334": "黄冈市",
    "5335": "黄冈市",
    "5336": "黄冈市",
    "5337": "黄冈市",
    "5338": "黄冈市",
    "5339": "黄冈市",
    # 孝感市 (7)
    "5350": "孝感市",
    "5351": "孝感市",
    "5352": "孝感市",
    "5353": "孝感市",
    "5355": "孝感市",
    "5356": "孝感市",
    "5357": "孝感市",
    # 咸宁市 (6)
    "5360": "咸宁市",
    "5362": "咸宁市",
    "5363": "咸宁市",
    "5364": "咸宁市",
    "5365": "咸宁市",
    "5366": "咸宁市",
    # 荆州市 (6)
    "5370": "荆州市",
    "5372": "荆州市",
    "5373": "荆州市",
    "5377": "荆州市",
    "5378": "荆州市",
    "5379": "荆州市",
    # 省直管市 (3)
    "5371": "仙桃市",
    "5374": "天门市",
    "5375": "潜江市",
    # 恩施土家族苗族自治州 (8)
    "5410": "恩施土家族苗族自治州",
    "5412": "恩施土家族苗族自治州",
    "5413": "恩施土家族苗族自治州",
    "5414": "恩施土家族苗族自治州",
    "5415": "恩施土家族苗族自治州",
    "5416": "恩施土家族苗族自治州",
    "5417": "恩施土家族苗族自治州",
    "5418": "恩施土家族苗族自治州",
}

BANK_CODE_TO_NAME: Dict[str, str] = {
    "102": "中国工商银行",
    "103": "中国农业银行",
    "104": "中国银行",
    "105": "中国建设银行",
    "201": "国家开发银行",
    "202": "中国进出口银行",
    "203": "中国农业发展银行",
    "301": "交通银行",
    "302": "中信银行",
    "303": "中国光大银行",
    "304": "华夏银行",
    "305": "中国民生银行",
    "306": "广发银行",
    "307": "平安银行",
    "308": "招商银行",
    "309": "兴业银行",
    "310": "上海浦东发展银行",
    "314": "农商银行",
    "315": "恒丰银行",
    "316": "浙商银行",
    "318": "渤海银行",
    "320": "村镇银行",
    "323": "武汉众邦银行",
    "402": "农商银行",
    "403": "中国邮政储蓄银行",
}

_IDENTIFIER_RE = re.compile(r"^[A-Za-z_][A-Za-z0-9_]*$")
_CITY_BANK_PREFIX_RE = re.compile(r"^(.+?银行)(?:股份有限公司|有限责任公司|营业部|分行|支行)")
_FALLBACK_BANK_PREFIX_RE = re.compile(
    r"^(.+?)(?:[\(（]中国[\)）](?:有限公司)?|股份有限公司|有限责任公司|有限公司)"
)


def _validate_identifier(name: str, label: str) -> str:
    if not _IDENTIFIER_RE.match(name):
        raise ValueError(f"Invalid SQL identifier for {label}: {name!r}")
    return name


def _sql_literal(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def normalize_bank_name(bank_code: str, branch_name: str) -> str:
    """Normalize head-office bank name from 3-digit bank code and full branch name."""
    cleaned = branch_name.strip()
    if bank_code in BANK_CODE_TO_NAME:
        return BANK_CODE_TO_NAME[bank_code]
    if bank_code == "313":
        match = _CITY_BANK_PREFIX_RE.match(cleaned)
        if match:
            return match.group(1).strip()[:64]
    match = _FALLBACK_BANK_PREFIX_RE.match(cleaned)
    if match:
        candidate = match.group(1).strip()
        if candidate:
            return candidate[:64]
    # Fallback to prefix up to 银行 if present
    idx = cleaned.find("银行")
    if idx > 0:
        return cleaned[: idx + 2].strip()[:64]
    return cleaned[:64]


def resolve_region(region_code: str, scope: str) -> Optional[Tuple[str, str]]:
    """Map a 4-digit PBOC region code to (province, city) for the configured scope."""
    if scope == "hubei":
        city = HUBEI_REGION_TO_CITY.get(region_code)
        if city:
            return ("湖北省", city)
        return None
    raise ValueError(f"Unsupported scope: {scope!r} (currently supported: 'hubei')")


def parse_cnaps_rows(
    rows: Iterable[Tuple[str, str]],
    scope: str = "hubei",
) -> Tuple[List[Tuple[str, str, str, str, str, str]], List[str]]:
    """Transform (cnaps_code, raw_branch_name) rows into normalized records.

    Returns (records, imported_provinces). Each record is:
      (cnaps_code, bank_code, bank_name, province, city, branch_name)
    """
    records_by_code: Dict[str, Tuple[str, str, str, str, str, str]] = {}
    provinces = set()
    for raw_code, raw_name in rows:
        code = (raw_code or "").strip()
        branch_name = " ".join((raw_name or "").strip().split())
        if len(code) != 12 or not code.isdigit() or not branch_name:
            continue
        bank_code = code[:3]
        if bank_code in EXCLUDED_BANK_CODES:
            continue
        region_code = code[3:7]
        resolved = resolve_region(region_code, scope)
        if resolved is None:
            continue
        province, city = resolved
        bank_name = normalize_bank_name(bank_code, branch_name)
        provinces.add(province)
        records_by_code[code] = (
            code,
            bank_code,
            bank_name[:64],
            province[:64],
            city[:64],
            branch_name[:128],
        )
    records = sorted(records_by_code.values(), key=lambda r: r[0])
    return records, sorted(provinces)


def read_sqlite_cnaps(sqlite_path: str) -> List[Tuple[str, str]]:
    """Read (cnaps_code, bank_name) rows from samelabs/cnaps SQLite database."""
    with sqlite3.connect(sqlite_path) as conn:
        cur = conn.execute("SELECT cnaps_code, bank_name FROM cnaps")
        return [(str(r[0] or ""), str(r[1] or "")) for r in cur.fetchall()]


def build_import_sql(
    records: List[Tuple[str, str, str, str, str, str]],
    provinces: List[str],
    schema: str = "public",
) -> str:
    """Build an atomic, idempotent PostgreSQL COPY + UPSERT + deactivation script."""
    safe_schema = _validate_identifier(schema, "schema")
    target = f'"{safe_schema}"."system_bank_branch"'

    csv_buf = io.StringIO()
    writer = csv.writer(csv_buf, lineterminator="\n")
    for row in records:
        writer.writerow(row)
    csv_payload = csv_buf.getvalue()

    lines = [
        "BEGIN;",
        "CREATE TEMP TABLE tmp_bank_branch (",
        "    cnaps_code varchar(32) NOT NULL,",
        "    bank_code varchar(16) NOT NULL,",
        "    bank_name varchar(64) NOT NULL,",
        "    province varchar(64) NOT NULL,",
        "    city varchar(64) NOT NULL,",
        "    branch_name varchar(128) NOT NULL",
        ") ON COMMIT DROP;",
        "COPY tmp_bank_branch (cnaps_code, bank_code, bank_name, province, city, branch_name) FROM STDIN WITH (FORMAT csv);",
    ]
    if csv_payload:
        lines.append(csv_payload.rstrip("\n"))
    lines.append(r"\.")
    lines.append(
        f"INSERT INTO {target} (cnaps_code, bank_code, bank_name, province, city, branch_name, active, update_time)\n"
        "SELECT cnaps_code, bank_code, bank_name, province, city, branch_name, true, CURRENT_TIMESTAMP\n"
        "FROM tmp_bank_branch\n"
        "ON CONFLICT (cnaps_code) DO UPDATE SET\n"
        "    bank_code = EXCLUDED.bank_code,\n"
        "    bank_name = EXCLUDED.bank_name,\n"
        "    province = EXCLUDED.province,\n"
        "    city = EXCLUDED.city,\n"
        "    branch_name = EXCLUDED.branch_name,\n"
        "    active = true,\n"
        "    update_time = CURRENT_TIMESTAMP;"
    )
    if provinces:
        province_list_sql = ", ".join(_sql_literal(p) for p in provinces)
        lines.append(
            f"UPDATE {target} t\n"
            "SET active = false, update_time = CURRENT_TIMESTAMP\n"
            f"WHERE t.province IN ({province_list_sql})\n"
            "  AND t.active = true\n"
            "  AND NOT EXISTS (\n"
            "      SELECT 1 FROM tmp_bank_branch s WHERE s.cnaps_code = t.cnaps_code\n"
            "  );"
        )
    lines.append("COMMIT;")
    return "\n".join(lines) + "\n"


def print_summary(records: List[Tuple[str, str, str, str, str, str]], provinces: List[str]) -> None:
    city_counts = Counter(r[4] for r in records)
    bank_counts = Counter(r[2] for r in records)
    print(f"Provinces: {', '.join(provinces)}")
    print(f"Total records: {len(records)}")
    print(f"Distinct cities ({len(city_counts)}):")
    for city, count in sorted(city_counts.items()):
        print(f"  {city}: {count}")
    print(f"Distinct banks ({len(bank_counts)}):")
    for bank, count in bank_counts.most_common():
        print(f"  {bank}: {count}")


def execute_psql(
    sql: str,
    psql_dsn: Optional[str],
    container: str,
    db: str,
    user: str,
) -> None:
    if psql_dsn:
        cmd = ["psql", psql_dsn, "-v", "ON_ERROR_STOP=1"]
    else:
        cmd = ["docker", "exec", "-i", container, "psql", "-U", user, "-d", db, "-v", "ON_ERROR_STOP=1"]
    result = subprocess.run(cmd, input=sql, text=True, capture_output=True)
    if result.returncode != 0:
        sys.stderr.write(result.stdout)
        sys.stderr.write(result.stderr)
        raise SystemExit(result.returncode)
    if result.stdout.strip():
        print(result.stdout.strip())


def download_sqlite(url: str, dest_path: str) -> None:
    os.makedirs(os.path.dirname(os.path.abspath(dest_path)), exist_ok=True)
    print(f"Downloading {url} -> {dest_path} ...")
    urllib.request.urlretrieve(url, dest_path)


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="Import samelabs/cnaps SQLite into PostgreSQL system_bank_branch.")
    parser.add_argument("--sqlite", required=True, help="Path to cnaps.db SQLite file.")
    parser.add_argument("--download", action="store_true", help="Download cnaps.db if --sqlite does not exist.")
    parser.add_argument("--url", default=DEFAULT_CNAPS_URL, help="Download URL when --download is set.")
    parser.add_argument("--scope", default="hubei", choices=["hubei"], help="Province scope to import.")
    parser.add_argument("--container", default="postgresql", help="Docker PostgreSQL container name.")
    parser.add_argument("--db", default="my-workbench", help="PostgreSQL database name.")
    parser.add_argument("--user", default="postgres", help="PostgreSQL user name.")
    parser.add_argument("--schema", default="public", help="Target PostgreSQL schema name.")
    parser.add_argument("--psql-dsn", default=None, help="Connect directly via psql DSN instead of docker exec.")
    parser.add_argument("--dry-run", action="store_true", help="Parse and print summary without writing to DB.")
    args = parser.parse_args(argv)

    if not os.path.exists(args.sqlite):
        if not args.download:
            sys.stderr.write(f"SQLite file not found: {args.sqlite} (pass --download to fetch it)\n")
            return 1
        download_sqlite(args.url, args.sqlite)

    raw_rows = read_sqlite_cnaps(args.sqlite)
    records, provinces = parse_cnaps_rows(raw_rows, scope=args.scope)
    print_summary(records, provinces)

    if args.dry_run:
        return 0
    if not records:
        sys.stderr.write("No matching records parsed; aborting import.\n")
        return 1

    sql = build_import_sql(records, provinces, schema=args.schema)
    execute_psql(sql, psql_dsn=args.psql_dsn, container=args.container, db=args.db, user=args.user)
    print(f"Successfully imported {len(records)} rows into {args.schema}.system_bank_branch.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
