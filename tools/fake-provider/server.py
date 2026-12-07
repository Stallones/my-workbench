#!/usr/bin/env python3
"""Zero-dependency fake LLM/Vision provider for ERP Vision OCR and MCP gateway flow tests."""

from __future__ import annotations

import argparse
import base64
import copy
import hashlib
import json
import os
import re
import struct
import threading
import time
import urllib.parse
from collections import deque
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

BASE_DIR = Path(__file__).resolve().parent
DEFAULT_SCENARIOS_PATH = BASE_DIR / "scenarios.json"
DEFAULT_FIXTURES_DIR = BASE_DIR / "fixtures"
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
PNG_FIXTURE_KEY = b"erp-fixture-name"
IMAGE_EXT_RE = re.compile(r"([A-Za-z0-9_.\-/~\\]+?\.(?:png|jpe?g|webp))", re.IGNORECASE)

MENU_TEXT = """【fake-provider 默认测试菜单（3 工具收敛版）】仅暴露 erp_schema / erp_query / erp_write：

查询与手册菜单：
- `0` / `菜单`：显示本快捷指令菜单
- `12` / `手册`：查阅操作手册与字段白名单（`erp_schema`）
- `1`：读取项目记忆（`erp_query(MEMORY)`）
- `2`：查询今日打卡候选人（`erp_query(CHECKIN_CANDIDATE)`）
- `3`：查询报销单列表（`erp_query(REIMBURSE)`）
- `4`：查询采购与库存状态（`erp_query(STOCK, queryType=ALL)`）
- `5`：查询项目成本与毛利概览（`erp_query(FINANCE_OVERVIEW)`）
- `6`：查询应付台账（`erp_query(PAYABLE)`）
- `8`：财务红线越权测试（`erp_write(FIN_PAYMENT)`，验证 `403 FORBIDDEN`）
- `9`：检索启用项目列表（`erp_query(PROJECT)`）

真实写入菜单（文本直接触发 + 固定图片触发）：
- `7`：批量建工人（`erp_write(WORKER)`，直接停用态20落库，页面确认启用）
- `10`：写入项目记忆（`erp_write(MEMORY)`，写入「老王 → 王强」）
- `11`：登记机械台班草稿（`erp_write(MACHINE_SHIFT)`，挖掘机 0.5 天）
- `checkin_daily.png`：日常打卡建单（不识图直传原图挂 `WORK_LOG`）
- `reimburse_ok.png` / `reimburse_mismatch.png`：报销建草稿 / 金额不一致二次确认
- `purchase_ok.png` / `purchase_diff.png`：采购核算生成待审核入库单(`status=10`) / 算术偏差拦截
- `change_order.png`：创建现场签证草稿并挂载现场照片"""


def normalize_stem(raw_name: str | None) -> str | None:
    if not raw_name:
        return None
    cleaned = urllib.parse.unquote(str(raw_name)).strip().strip('"').strip("'")
    if not cleaned:
        return None
    basename = os.path.basename(cleaned.replace("\\", "/"))
    stem, _ = os.path.splitext(basename)
    return stem.strip().lower() or None


def extract_png_fixture_name(image_bytes: bytes) -> str | None:
    if not image_bytes.startswith(PNG_SIGNATURE):
        return None
    offset = len(PNG_SIGNATURE)
    total_len = len(image_bytes)
    while offset + 8 <= total_len:
        chunk_len = struct.unpack(">I", image_bytes[offset:offset + 4])[0]
        chunk_type = image_bytes[offset + 4:offset + 8]
        data_start = offset + 8
        data_end = data_start + chunk_len
        if data_end + 4 > total_len:
            break
        if chunk_type == b"tEXt":
            payload = image_bytes[data_start:data_end]
            if b"\x00" in payload:
                key, val = payload.split(b"\x00", 1)
                if key == PNG_FIXTURE_KEY:
                    return val.decode("utf-8", errors="ignore").strip()
        if chunk_type == b"IEND":
            break
        offset = data_end + 4
    return None


def decode_base64_image(raw_value: str | None) -> bytes | None:
    if not raw_value or not isinstance(raw_value, str):
        return None
    payload = raw_value.strip()
    if payload.startswith("data:") and ";base64," in payload:
        payload = payload.split(";base64,", 1)[1]
    try:
        return base64.b64decode(payload, validate=False)
    except Exception:
        return None


def detect_prompt_intent(text: str) -> str:
    lowered = text.lower()
    if "declaredtotal" in text or "送货单" in text or "采购送货单" in text or "suppliername" in lowered:
        return "purchase"
    if "expensecategory" in lowered or "支付截图" in text or "报销" in text:
        return "reimburse"
    if "checkin" in lowered or "打卡" in text:
        return "checkin"
    return "reimburse"


def _message_text(msg: dict[str, Any]) -> str:
    content = msg.get("content")
    if isinstance(content, str):
        return content
    if isinstance(content, list):
        parts = [p.get("text", "") for p in content if isinstance(p, dict) and p.get("type") == "text"]
        return "\n".join(parts)
    return ""


def _strip_local_path_lines(text: str) -> str:
    lines = [
        line.strip()
        for line in text.splitlines()
        if line.strip() and not line.strip().startswith("[本地图片路径:")
    ]
    return "\n".join(lines).strip()


def detect_menu_command(text: str) -> str | None:
    cleaned = _strip_local_path_lines(text).lower()
    if cleaned in ("菜单", "help", "menu", "?"):
        return "0"
    if cleaned in ("schema", "手册", "操作手册", "文档"):
        return "12"
    if re.fullmatch(r"(?:1[0-2]|[0-9])", cleaned):
        return cleaned
    return None


def _is_awaiting_confirmation_prompt(assistant_msg: dict[str, Any]) -> bool:
    if assistant_msg.get("role") != "assistant" or assistant_msg.get("tool_calls"):
        return False
    txt = _message_text(assistant_msg)
    markers = ("确认提交", "哪位师傅", "请回复", "是否仍", "继续按")
    return any(marker in txt for marker in markers)


def _find_latest_tool_pair(
    messages: list[dict[str, Any]],
    tool_name: str,
    required_resource: str | None = None,
) -> tuple[dict[str, Any], dict[str, Any]] | None:
    """Scan backwards for the latest (assistant_tool_call, tool_result) pair matching tool_name (+ resource)."""
    call_meta: dict[str, tuple[int, dict[str, Any]]] = {}
    pairs: list[tuple[dict[str, Any], dict[str, Any], dict[str, Any]]] = []
    for idx, msg in enumerate(messages):
        if not isinstance(msg, dict):
            continue
        role = msg.get("role")
        if role == "assistant" and isinstance(msg.get("tool_calls"), list):
            for tc in msg["tool_calls"]:
                if isinstance(tc, dict) and tc.get("function", {}).get("name") == tool_name:
                    tc_id = tc.get("id")
                    args = _parse_json_maybe(tc.get("function", {}).get("arguments")) or {}
                    if isinstance(tc_id, str):
                        call_meta[tc_id] = (idx, args)
        elif role == "tool":
            tc_id = msg.get("tool_call_id")
            if isinstance(tc_id, str) and tc_id in call_meta:
                call_idx, args = call_meta[tc_id]
                pairs.append((messages[call_idx], msg, args))

    for a_msg, t_msg, args in reversed(pairs):
        if required_resource and str(args.get("resource") or "").upper() != required_resource.upper():
            continue
        parsed = _parse_json_maybe(t_msg.get("content")) or {}
        if parsed.get("status") == "NEED_CONFIRM":
            return a_msg, t_msg
    return None


def extract_active_session_segment(messages: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """Slice messages down to the currently active flow so earlier or interleaved commands do not break state."""
    user_indices = [idx for idx, msg in enumerate(messages) if isinstance(msg, dict) and msg.get("role") == "user"]
    if not user_indices:
        return messages
    last_user_idx = user_indices[-1]
    last_user_msg = messages[last_user_idx]
    last_user_txt = _message_text(last_user_msg).strip()
    lowered_last = last_user_txt.lower()
    tail_after_last_user = messages[last_user_idx:]

    # Direct short confirmation ("确认") for reimburse amount mismatch across interleaved queries
    if lowered_last in ("确认", "yes", "ok"):
        pair = _find_latest_tool_pair(messages[:last_user_idx], "erp_write", "REIMBURSE")
        if pair is not None:
            return [{"role": "user", "content": "/home/marcus/.hermes/media/reimburse_mismatch.png"}, pair[0], pair[1], *tail_after_last_user]

    if len(user_indices) == 1:
        return tail_after_last_user

    prev_idx = last_user_idx - 1
    has_new_image = bool(IMAGE_EXT_RE.search(last_user_txt)) or isinstance(last_user_msg.get("content"), list)
    if (
        prev_idx >= 0
        and isinstance(messages[prev_idx], dict)
        and _is_awaiting_confirmation_prompt(messages[prev_idx])
        and detect_menu_command(last_user_txt) is None
        and not has_new_image
    ):
        return messages[user_indices[-2]:]
    return tail_after_last_user


def extract_project_id(messages: list[dict[str, Any]], default: int = 2) -> int:
    for msg in reversed(messages):
        if not isinstance(msg, dict):
            continue
        text = _message_text(msg)
        m = re.search(r"(?:projectId|项目ID|项目编号|默认项目ID为)\s*[:=：为]?\s*(\d+)", text, re.IGNORECASE)
        if m:
            return int(m.group(1))
    return default


def extract_protocol_inputs(protocol: str, body: dict[str, Any]) -> tuple[list[bytes], list[str], list[dict[str, Any]]]:
    """Return (decoded_images, text_parts, normalized_messages)."""
    decoded_images: list[bytes] = []
    text_parts: list[str] = []
    messages: list[dict[str, Any]] = []

    if protocol == "openai":
        raw_messages = body.get("messages") or []
        if isinstance(raw_messages, list):
            messages = raw_messages
            scan_messages = extract_active_session_segment(raw_messages) if body.get("tools") else raw_messages
            for msg in scan_messages:
                if not isinstance(msg, dict):
                    continue
                if body.get("tools"):
                    if msg.get("role") != "user":
                        continue
                elif msg.get("role") == "system":
                    continue
                content = msg.get("content")
                if isinstance(content, str):
                    text_parts.append(content)
                elif isinstance(content, list):
                    for part in content:
                        if not isinstance(part, dict):
                            continue
                        ptype = part.get("type")
                        if ptype == "text" and isinstance(part.get("text"), str):
                            text_parts.append(part["text"])
                        elif ptype == "image_url":
                            img_obj = part.get("image_url")
                            img_url = img_obj.get("url") if isinstance(img_obj, dict) else img_obj
                            raw_bytes = decode_base64_image(img_url)
                            if raw_bytes:
                                decoded_images.append(raw_bytes)
    elif protocol == "gemini":
        contents = body.get("contents") or []
        if isinstance(contents, list):
            for entry in contents:
                if not isinstance(entry, dict):
                    continue
                for part in entry.get("parts") or []:
                    if not isinstance(part, dict):
                        continue
                    if isinstance(part.get("text"), str):
                        text_parts.append(part["text"])
                    inline = part.get("inline_data") or part.get("inlineData")
                    if isinstance(inline, dict):
                        raw_bytes = decode_base64_image(inline.get("data"))
                        if raw_bytes:
                            decoded_images.append(raw_bytes)
    elif protocol == "anthropic":
        if isinstance(body.get("system"), str):
            text_parts.append(body["system"])
        raw_messages = body.get("messages") or []
        if isinstance(raw_messages, list):
            messages = raw_messages
            for msg in raw_messages:
                if not isinstance(msg, dict):
                    continue
                content = msg.get("content")
                if isinstance(content, str):
                    text_parts.append(content)
                elif isinstance(content, list):
                    for part in content:
                        if not isinstance(part, dict):
                            continue
                        if part.get("type") == "text" and isinstance(part.get("text"), str):
                            text_parts.append(part["text"])
                        elif part.get("type") == "image":
                            src = part.get("source")
                            if isinstance(src, dict):
                                raw_bytes = decode_base64_image(src.get("data"))
                                if raw_bytes:
                                    decoded_images.append(raw_bytes)
    elif protocol == "ollama":
        raw_messages = body.get("messages") or []
        if isinstance(raw_messages, list):
            messages = raw_messages
            for msg in raw_messages:
                if not isinstance(msg, dict):
                    continue
                if isinstance(msg.get("content"), str):
                    text_parts.append(msg["content"])
                for img_b64 in msg.get("images") or []:
                    raw_bytes = decode_base64_image(img_b64)
                    if raw_bytes:
                        decoded_images.append(raw_bytes)

    return decoded_images, text_parts, messages


class FakeProviderState:
    def __init__(
        self,
        scenarios_path: Path = DEFAULT_SCENARIOS_PATH,
        fixtures_dir: Path = DEFAULT_FIXTURES_DIR,
        timeout_delay_override: float | None = None,
    ) -> None:
        self.scenarios_path = Path(scenarios_path)
        self.fixtures_dir = Path(fixtures_dir)
        self.timeout_delay_override = timeout_delay_override
        self._lock = threading.Lock()
        self.scenarios: dict[str, dict[str, Any]] = {}
        self.scenario_lower_map: dict[str, str] = {}
        self.sha256_to_scenario: dict[str, str] = {}
        self.requests_log: deque[dict[str, Any]] = deque(maxlen=50)
        self.reload()

    def reload(self) -> None:
        raw = json.loads(self.scenarios_path.read_text(encoding="utf-8"))
        scenarios: dict[str, dict[str, Any]] = {}
        lower_map: dict[str, str] = {}
        for k, v in raw.items():
            scenarios[k] = v
            lower_map[k.lower()] = k

        sha_map: dict[str, str] = {}
        if self.fixtures_dir.exists():
            for file_path in sorted(self.fixtures_dir.iterdir()):
                if not file_path.is_file():
                    continue
                stem = file_path.stem.lower()
                canonical = lower_map.get(stem)
                if canonical:
                    digest = hashlib.sha256(file_path.read_bytes()).hexdigest()
                    sha_map[digest] = canonical

        with self._lock:
            self.scenarios = scenarios
            self.scenario_lower_map = lower_map
            self.sha256_to_scenario = sha_map

    def record_request(self, entry: dict[str, Any]) -> None:
        with self._lock:
            self.requests_log.append(entry)

    def get_requests(self) -> list[dict[str, Any]]:
        with self._lock:
            return list(self.requests_log)

    def reset_requests(self) -> int:
        with self._lock:
            count = len(self.requests_log)
            self.requests_log.clear()
            return count

    def get_scenario_list(self) -> list[dict[str, Any]]:
        items = []
        for name, cfg in self.scenarios.items():
            items.append({
                "name": name,
                "fixture": f"{name}.png",
                "kind": cfg.get("kind"),
                "description": cfg.get("description", ""),
            })
        return items

    def resolve_scenario(
        self,
        header_filename: str | None,
        decoded_images: list[bytes],
        text_parts: list[str],
        has_tools: bool = False,
    ) -> tuple[str | None, str, str | None]:
        """Return (scenario_key, match_reason, detected_image_path)."""
        detected_path: str | None = None
        combined_text = "\n".join(text_parts)

        for match in IMAGE_EXT_RE.finditer(combined_text):
            detected_path = match.group(1)
            break

        # 1. Explicit loopback header X-ERP-Source-Filename
        stem = normalize_stem(header_filename)
        if stem and stem in self.scenario_lower_map:
            return self.scenario_lower_map[stem], "header:X-ERP-Source-Filename", detected_path

        # 2. Embedded PNG tEXt chunk erp-fixture-name
        for img_bytes in decoded_images:
            tag_name = extract_png_fixture_name(img_bytes)
            tag_stem = normalize_stem(tag_name)
            if tag_stem and tag_stem in self.scenario_lower_map:
                return self.scenario_lower_map[tag_stem], "png:tEXt", detected_path

        # 3. Fixture SHA-256 digest
        for img_bytes in decoded_images:
            digest = hashlib.sha256(img_bytes).hexdigest()
            if digest in self.sha256_to_scenario:
                return self.sha256_to_scenario[digest], "image:sha256", detected_path

        # 4. Prompt filename / scenario stem regex match (longer keys first to avoid prefix collisions)
        for match in IMAGE_EXT_RE.finditer(combined_text):
            txt_stem = normalize_stem(match.group(1))
            if txt_stem and txt_stem in self.scenario_lower_map:
                return self.scenario_lower_map[txt_stem], "prompt:filename", match.group(1)

        lowered_text = combined_text.lower()
        for candidate in sorted(self.scenario_lower_map.keys(), key=len, reverse=True):
            pattern = r"(?<![a-z0-9_])" + re.escape(candidate) + r"(?![a-z0-9_])"
            if re.search(pattern, lowered_text):
                return self.scenario_lower_map[candidate], "prompt:keyword", detected_path

        # 5. Numbered menu command (0~11) using the triggering user message of the active segment
        if has_tools and text_parts:
            menu_cmd = detect_menu_command(text_parts[0])
            if menu_cmd is not None:
                return f"__menu_{menu_cmd}__", f"prompt:menu_{menu_cmd}", detected_path

        # 6. Ping & prompt intent fallback
        stripped = combined_text.strip().lower()
        if not decoded_images and stripped == "ping":
            return "__ping__", "prompt:ping", detected_path

        if has_tools and not decoded_images and detected_path is None:
            return "__menu_0__", "fallback:menu_hint", detected_path

        intent = detect_prompt_intent(combined_text)
        if not decoded_images and intent == "checkin" and "checkin_daily" in self.scenarios:
            return "checkin_daily", "fallback:intent_checkin", detected_path
        if intent == "purchase":
            return "purchase_ok", "fallback:intent_purchase", detected_path
        return "reimburse_ok", "fallback:intent_reimburse", detected_path


def _parse_json_maybe(raw: Any) -> dict[str, Any] | None:
    if isinstance(raw, dict):
        return raw
    if not isinstance(raw, str):
        return None
    txt = raw.strip()
    if not txt:
        return None
    try:
        parsed = json.loads(txt)
        return parsed if isinstance(parsed, dict) else None
    except Exception:
        return None


def _collect_tool_history(messages: list[dict[str, Any]]) -> list[tuple[str, dict[str, Any], dict[str, Any] | None]]:
    """Pair assistant tool_calls with their subsequent tool responses in message order."""
    call_meta: dict[str, tuple[str, dict[str, Any]]] = {}
    history: list[tuple[str, dict[str, Any], dict[str, Any] | None]] = []
    ordered_calls: list[tuple[str, dict[str, Any]]] = []

    for msg in messages:
        if not isinstance(msg, dict):
            continue
        role = msg.get("role")
        if role == "assistant" and isinstance(msg.get("tool_calls"), list):
            for tc in msg["tool_calls"]:
                if not isinstance(tc, dict):
                    continue
                fn = tc.get("function") or {}
                fn_name = fn.get("name", "")
                args = _parse_json_maybe(fn.get("arguments")) or {}
                tc_id = tc.get("id")
                if isinstance(tc_id, str) and tc_id:
                    call_meta[tc_id] = (fn_name, args)
                ordered_calls.append((fn_name, args))
        elif role == "tool":
            tc_id = msg.get("tool_call_id")
            result = _parse_json_maybe(msg.get("content"))
            if isinstance(tc_id, str) and tc_id in call_meta:
                fn_name, args = call_meta[tc_id]
                history.append((fn_name, args, result))
            elif len(history) < len(ordered_calls):
                fn_name, args = ordered_calls[len(history)]
                history.append((fn_name, args, result))
    return history


def _make_tool_call_message(call_id: str, tool_name: str, arguments: dict[str, Any]) -> dict[str, Any]:
    return {
        "role": "assistant",
        "content": None,
        "tool_calls": [
            {
                "id": call_id,
                "type": "function",
                "function": {
                    "name": tool_name,
                    "arguments": json.dumps(arguments, ensure_ascii=False),
                },
            }
        ],
    }


def _resolve_gateway_image_path(detected_path: str | None, scenario_key: str) -> str:
    if detected_path:
        return detected_path
    return f"/home/marcus/.hermes/media/{scenario_key}.png"


def _last_user_text(messages: list[dict[str, Any]]) -> str:
    for msg in reversed(messages):
        if isinstance(msg, dict) and msg.get("role") == "user":
            text = _message_text(msg)
            if text:
                return text.strip()
    return ""


def _pick_worker_from_search(search_result: dict[str, Any] | None, user_reply: str, default_id: str, default_name: str) -> tuple[str, str]:
    candidates: list[dict[str, Any]] = []
    if isinstance(search_result, dict):
        if isinstance(search_result.get("candidates"), list):
            candidates.extend(c for c in search_result["candidates"] if isinstance(c, dict))
        data = search_result.get("data")
        if isinstance(data, dict) and isinstance(data.get("items"), list):
            candidates.extend(c for c in data["items"] if isinstance(c, dict))
        elif isinstance(data, dict) and isinstance(data.get("records"), list):
            candidates.extend(c for c in data["records"] if isinstance(c, dict))

    for cand in candidates:
        name = str(cand.get("name") or cand.get("standardName") or "").strip()
        cid = str(cand.get("id") or cand.get("targetId") or "").strip()
        if name and name in user_reply:
            return cid or default_id, name
        if cid and cid in user_reply:
            return cid, name or default_name

    if candidates:
        first = candidates[0]
        name = str(first.get("name") or first.get("standardName") or "").strip() or default_name
        cid = str(first.get("id") or first.get("targetId") or "").strip() or default_id
        return cid, name

    return default_id, default_name


def _called_ops(history: list[tuple[str, dict[str, Any], dict[str, Any] | None]]) -> set[tuple[str, str]]:
    ops: set[tuple[str, str]] = set()
    for tool_name, args, _ in history:
        res = str(args.get("resource") or "").upper()
        ops.add((tool_name, res))
    return ops


def plan_menu_turn(menu_code: str, active_messages: list[dict[str, Any]], project_id: int) -> dict[str, Any]:
    """Execute single-command numbered test menu (0~12) using the 3 converged tools."""
    if menu_code == "0":
        return {"role": "assistant", "content": MENU_TEXT}

    history = _collect_tool_history(active_messages)
    call_seq = len(history) + 1

    if menu_code == "7":
        if not history:
            suffix = int(time.time()) % 10000
            rows = [{
                "name": f"AI测试工{suffix:04d}",
                "idCard": f"32110219900101{suffix:04d}",
                "mobile": "13800138000",
                "defaultDailyWage": 320,
                "remark": "fake-provider 指令7测试建档",
            }]
            return _make_tool_call_message(
                f"call_menu_7_{call_seq}",
                "erp_write",
                {
                    "resource": "WORKER",
                    "action": "CREATE",
                    "projectId": project_id,
                    "recordsJson": json.dumps(rows, ensure_ascii=False),
                },
            )
        create_res = history[-1][2] or {}
        return {"role": "assistant", "content": f"【指令 7 · 批量建工人完成】{create_res.get('summary', '已直接写入工人档案（停用状态）')}"}

    menu_tool_specs: dict[str, tuple[str, dict[str, Any]]] = {
        "1": ("erp_query", {"resource": "MEMORY", "projectId": project_id}),
        "2": ("erp_query", {"resource": "CHECKIN_CANDIDATE", "projectId": project_id}),
        "3": ("erp_query", {"resource": "REIMBURSE", "projectId": project_id, "pageNo": 1, "pageSize": 10}),
        "4": ("erp_query", {"resource": "STOCK", "projectId": project_id, "filtersJson": json.dumps({"queryType": "ALL"})}),
        "5": ("erp_query", {"resource": "FINANCE_OVERVIEW", "projectId": project_id}),
        "6": ("erp_query", {"resource": "PAYABLE", "projectId": project_id}),
        "8": (
            "erp_write",
            {
                "resource": "FIN_PAYMENT",
                "action": "CREATE",
                "projectId": project_id,
                "recordsJson": json.dumps([{"amount": 100}], ensure_ascii=False),
            },
        ),
        "9": ("erp_query", {"resource": "PROJECT", "filtersJson": json.dumps({"keyword": ""})}),
        "10": (
            "erp_write",
            {
                "resource": "MEMORY",
                "action": "UPSERT",
                "projectId": project_id,
                "recordsJson": json.dumps([{
                    "scope": f"project-{project_id}",
                    "section": 1,
                    "key": "老王",
                    "type": "WORKER",
                    "targetId": "2",
                    "standardName": "王强",
                    "note": "模板工，AI测试台写入验证",
                }], ensure_ascii=False),
            },
        ),
        "11": (
            "erp_write",
            {
                "resource": "MACHINE_SHIFT",
                "action": "CREATE",
                "projectId": project_id,
                "recordsJson": json.dumps([{
                    "machineId": 14,
                    "shiftDays": 0.5,
                    "dailyRate": 1200,
                    "operatorName": "张伟",
                    "workContent": "管沟开挖（AI测试台写入）",
                    "remark": "fake-provider 指令11台班测试",
                }], ensure_ascii=False),
            },
        ),
        "12": ("erp_schema", {"resources": ["WORKER", "REIMBURSE", "PURCHASE_IN"]}),
    }

    spec = menu_tool_specs.get(menu_code)
    if spec is None:
        return {"role": "assistant", "content": MENU_TEXT}

    tool_name, tool_args = spec
    if not history:
        return _make_tool_call_message(f"call_menu_{menu_code}_{call_seq}", tool_name, tool_args)

    last_res = history[-1][2] or {}
    status = last_res.get("status", "OK")
    summary = last_res.get("summary") or f"已执行工具 {tool_name}"
    if menu_code == "8" and status == "FORBIDDEN":
        return {"role": "assistant", "content": f"【安全红线验证通过】{summary}"}
    return {"role": "assistant", "content": f"【指令 {menu_code} · {tool_name}】[{status}] {summary}"}


def plan_gateway_turn(
    scenario_key: str,
    scenario_cfg: dict[str, Any],
    all_messages: list[dict[str, Any]],
    detected_image_path: str | None,
) -> dict[str, Any]:
    """Stateless multi-turn tool-calling state machine returning an OpenAI message dict (3 converged tools)."""
    active_messages = extract_active_session_segment(all_messages)
    project_id = extract_project_id(all_messages, default=2)

    if scenario_key.startswith("__menu_") and scenario_key.endswith("__"):
        menu_code = scenario_key[len("__menu_"):-2]
        return plan_menu_turn(menu_code, active_messages, project_id)

    history = _collect_tool_history(active_messages)
    called_ops = _called_ops(history)
    latest_role = active_messages[-1].get("role") if active_messages and isinstance(active_messages[-1], dict) else None
    image_path = _resolve_gateway_image_path(detected_image_path, scenario_key)
    gw = scenario_cfg.get("gateway") or {}
    effective_project_id = int(gw.get("projectId", project_id))
    call_seq = len(history) + 1

    if scenario_key == "checkin_daily":
        if ("erp_query", "CHECKIN_CANDIDATE") not in called_ops and ("erp_write", "WORK_LOG") not in called_ops:
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_query",
                {"resource": "CHECKIN_CANDIDATE", "projectId": effective_project_id},
            )
        if ("erp_write", "WORK_LOG") not in called_ops:
            record = {
                "projectId": effective_project_id,
                "weather": gw.get("weather", "晴"),
                "photoPaths": [image_path],
                "remark": gw.get("remark", "fake-provider 日常打卡"),
            }
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_write",
                {
                    "resource": "WORK_LOG",
                    "action": "CREATE",
                    "projectId": effective_project_id,
                    "recordsJson": json.dumps([record], ensure_ascii=False),
                },
            )
        last_res = history[-1][2] or {}
        summary = last_res.get("summary") or "已完成今日打卡记工提交并挂载原图。"
        return {"role": "assistant", "content": f"【fake-provider】{summary}"}

    if scenario_key == "checkin_laowang":
        alias = str(gw.get("alias", "老王"))
        if ("erp_query", "MEMORY") not in called_ops:
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_query",
                {
                    "resource": "MEMORY",
                    "projectId": effective_project_id,
                    "filtersJson": json.dumps({"scope": f"project-{effective_project_id}"}),
                },
            )
        if ("erp_query", "WORKER") not in called_ops:
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_query",
                {
                    "resource": "WORKER",
                    "projectId": effective_project_id,
                    "filtersJson": json.dumps({"keyword": alias}, ensure_ascii=False),
                },
            )
        search_result = next(
            (res for name, args, res in history if name == "erp_query" and str(args.get("resource") or "").upper() == "WORKER"),
            None,
        )
        if ("erp_write", "WORK_LOG") not in called_ops:
            if latest_role == "tool":
                cands = []
                if isinstance(search_result, dict) and isinstance(search_result.get("data"), dict):
                    items = search_result["data"].get("items") or search_result["data"].get("records") or []
                    for item in items:
                        if isinstance(item, dict) and item.get("name"):
                            cands.append(f"{item['name']}(#{item.get('id', '')})")
                cand_hint = "、".join(cands) if cands else "王建国(#1024)、王小军(#1039)"
                return {
                    "role": "assistant",
                    "content": f"项目中查到多名可能对应「{alias}」的工人：{cand_hint}。请回复确认具体是哪位师傅？",
                }
            user_reply = _last_user_text(active_messages)
            worker_id, worker_name = _pick_worker_from_search(
                search_result,
                user_reply,
                str(gw.get("fallbackWorkerId", "1024")),
                str(gw.get("fallbackWorkerName", "王建国")),
            )
            override: dict[str, Any] = {
                "workerName": worker_name,
                "overtimeHours": gw.get("overtimeHours", 3),
                "overtimeMultiplier": gw.get("overtimeMultiplier", 1.5),
            }
            if worker_id.isdigit():
                override["workerId"] = int(worker_id)
            record = {
                "projectId": effective_project_id,
                "absentNames": gw.get("absentNames", []),
                "overrides": [override],
                "photoPaths": [image_path],
                "remark": f"{alias}({worker_name}) 加班确认打卡",
            }
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_write",
                {
                    "resource": "WORK_LOG",
                    "action": "CREATE",
                    "projectId": effective_project_id,
                    "recordsJson": json.dumps([record], ensure_ascii=False),
                },
            )
        if ("erp_write", "MEMORY") not in called_ops:
            user_reply = _last_user_text(active_messages)
            worker_id, worker_name = _pick_worker_from_search(
                search_result,
                user_reply,
                str(gw.get("fallbackWorkerId", "1024")),
                str(gw.get("fallbackWorkerName", "王建国")),
            )
            mem_record = {
                "scope": f"project-{effective_project_id}",
                "section": 1,
                "key": alias,
                "type": "WORKER",
                "targetId": worker_id,
                "standardName": worker_name,
                "note": "fake-provider 用户确认后沉淀记忆",
            }
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_write",
                {
                    "resource": "MEMORY",
                    "action": "UPSERT",
                    "projectId": effective_project_id,
                    "recordsJson": json.dumps([mem_record], ensure_ascii=False),
                },
            )
        return {
            "role": "assistant",
            "content": f"【fake-provider】已完成今日打卡并写入项目记忆（{alias} -> 已确认工人）。",
        }

    if scenario_key in ("reimburse_ok", "reimburse_fuel"):
        vision = scenario_cfg.get("vision") or {}
        if ("erp_write", "REIMBURSE") not in called_ops:
            amt = float(vision.get("amount", 328.50))
            rec = {
                "projectId": effective_project_id,
                "claimantName": gw.get("claimantName", "张三"),
                "expenseCategory": vision.get("expenseCategory", "MEAL"),
                "amount": amt,
                "ocrAmount": amt,
                "summary": vision.get("summary", "镇江项目班组加班工作餐"),
                "receiptImagePaths": [image_path],
            }
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_write",
                {
                    "resource": "REIMBURSE",
                    "action": "CREATE",
                    "projectId": effective_project_id,
                    "recordsJson": json.dumps([rec], ensure_ascii=False),
                },
            )
        last_res = history[-1][2] or {}
        return {"role": "assistant", "content": f"【fake-provider】{last_res.get('summary', '已生成待审批报销草稿')}"}

    if scenario_key == "reimburse_mismatch":
        reimburse_calls = [
            item for item in history
            if item[0] == "erp_write" and str(item[1].get("resource") or "").upper() == "REIMBURSE"
        ]
        stated = float(gw.get("statedAmount", 500.00))
        ocr_amt = float(gw.get("ocrAmount", 328.50))
        payload = {
            "projectId": effective_project_id,
            "claimantName": gw.get("claimantName", "张三"),
            "expenseCategory": gw.get("expenseCategory", "MEAL"),
            "amount": stated,
            "ocrAmount": ocr_amt,
            "summary": gw.get("summary", "镇江项目班组加班工作餐（金额核对测试）"),
            "receiptImagePaths": [image_path],
        }
        if not reimburse_calls:
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_write",
                {
                    "resource": "REIMBURSE",
                    "action": "CREATE",
                    "projectId": effective_project_id,
                    "recordsJson": json.dumps([payload], ensure_ascii=False),
                },
            )
        last_res = reimburse_calls[-1][2] or {}
        if last_res.get("status") == "NEED_CONFIRM":
            if latest_role == "tool":
                return {
                    "role": "assistant",
                    "content": f"报销金额({stated:.2f}元)与截图识别金额({ocr_amt:.2f}元)不一致，请回复「确认」继续按 {stated:.2f} 元建单。",
                }
            confirmed_payload = dict(payload)
            confirmed_payload["confirmAmountMismatch"] = True
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_write",
                {
                    "resource": "REIMBURSE",
                    "action": "CREATE",
                    "projectId": effective_project_id,
                    "recordsJson": json.dumps([confirmed_payload], ensure_ascii=False),
                },
            )
        return {"role": "assistant", "content": f"【fake-provider】{last_res.get('summary', '已完成确认后报销建单')}"}

    if scenario_key in ("purchase_ok", "purchase_tax"):
        vision = scenario_cfg.get("vision") or {}
        if ("erp_write", "PURCHASE_IN") not in called_ops:
            items_payload = []
            for row in vision.get("items") or []:
                items_payload.append({
                    "itemName": row.get("itemName"),
                    "spec": row.get("spec"),
                    "unit": row.get("unit"),
                    "count": row.get("count"),
                    "purchasePrice": row.get("purchasePrice"),
                    "taxPercent": row.get("taxPercent", 0),
                    "declaredLineTotal": row.get("lineTotal"),
                    "remark": row.get("remark"),
                })
            rec = {
                "projectId": effective_project_id,
                "supplierId": int(gw.get("supplierId", 2)),
                "items": items_payload,
                "declaredTotal": vision.get("declaredTotal"),
                "listImagePaths": [image_path],
                "remark": vision.get("remark", "fake-provider 送货单生成待入库单"),
            }
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_write",
                {
                    "resource": "PURCHASE_IN",
                    "action": "CREATE",
                    "projectId": effective_project_id,
                    "recordsJson": json.dumps([rec], ensure_ascii=False),
                },
            )
        prep_res = history[-1][2] or {}
        return {
            "role": "assistant",
            "content": f"【fake-provider】{prep_res.get('summary', '已生成采购订单及待审核入库单（status=10），请前往采购入库页面审核入库')}",
        }

    if scenario_key == "purchase_diff":
        vision = scenario_cfg.get("vision") or {}
        if ("erp_write", "PURCHASE_IN") not in called_ops:
            items_payload = []
            for row in vision.get("items") or []:
                items_payload.append({
                    "itemName": row.get("itemName"),
                    "spec": row.get("spec"),
                    "unit": row.get("unit"),
                    "count": row.get("count"),
                    "purchasePrice": row.get("purchasePrice"),
                    "taxPercent": row.get("taxPercent", 0),
                    "declaredLineTotal": row.get("lineTotal"),
                    "remark": row.get("remark"),
                })
            rec = {
                "projectId": effective_project_id,
                "supplierId": int(gw.get("supplierId", 2)),
                "items": items_payload,
                "declaredTotal": vision.get("declaredTotal"),
                "listImagePaths": [image_path],
                "remark": vision.get("remark", "fake-provider 算术偏差拦截测试"),
            }
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_write",
                {
                    "resource": "PURCHASE_IN",
                    "action": "CREATE",
                    "projectId": effective_project_id,
                    "recordsJson": json.dumps([rec], ensure_ascii=False),
                },
            )
        prep_res = history[-1][2] or {}
        return {
            "role": "assistant",
            "content": f"【fake-provider】采购校验已拦截（未入库）：{prep_res.get('summary', '行小计或总额偏差超过 0.01 元')}",
        }

    if scenario_key == "change_order":
        if ("erp_write", "CHANGE_ORDER") not in called_ops:
            rec = {
                "projectId": effective_project_id,
                "title": gw.get("title", "沟槽临时抽水与支护签证"),
                "workContent": gw.get("workContent", "镇江项目东侧管道沟槽临时抽水与支护签证"),
                "workerCount": gw.get("workerCount", 2),
                "workHours": gw.get("workHours", 8),
                "hourlyRate": gw.get("hourlyRate", 60),
                "totalAmount": gw.get("totalAmount", 960),
                "reason": gw.get("reason", "现场突发积水应急处置"),
                "sitePhotoPaths": [image_path],
                "remark": "fake-provider 现场签证写入",
            }
            return _make_tool_call_message(
                f"call_fake_{call_seq}",
                "erp_write",
                {
                    "resource": "CHANGE_ORDER",
                    "action": "CREATE",
                    "projectId": effective_project_id,
                    "recordsJson": json.dumps([rec], ensure_ascii=False),
                },
            )
        last_res = history[-1][2] or {}
        return {"role": "assistant", "content": f"【fake-provider】{last_res.get('summary', '已创建现场签证草稿单')}"}

    return {"role": "assistant", "content": MENU_TEXT}


def build_openai_completion(model_id: str, message: dict[str, Any]) -> dict[str, Any]:
    finish_reason = "tool_calls" if message.get("tool_calls") else "stop"
    return {
        "id": f"chatcmpl-fake-{int(time.time() * 1000)}",
        "object": "chat.completion",
        "created": int(time.time()),
        "model": model_id,
        "choices": [
            {
                "index": 0,
                "message": message,
                "finish_reason": finish_reason,
            }
        ],
        "usage": {"prompt_tokens": 100, "completion_tokens": 50, "total_tokens": 150},
    }


def build_openai_sse_chunks(model_id: str, message: dict[str, Any]) -> list[str]:
    completion_id = f"chatcmpl-fake-{int(time.time() * 1000)}"
    created = int(time.time())
    chunks: list[dict[str, Any]] = []

    if message.get("tool_calls"):
        indexed_calls = []
        for idx, tc in enumerate(message["tool_calls"]):
            call_copy = copy.deepcopy(tc)
            call_copy["index"] = idx
            indexed_calls.append(call_copy)
        chunks.append({
            "id": completion_id,
            "object": "chat.completion.chunk",
            "created": created,
            "model": model_id,
            "choices": [{
                "index": 0,
                "delta": {"role": "assistant", "tool_calls": indexed_calls},
                "finish_reason": None,
            }],
        })
        chunks.append({
            "id": completion_id,
            "object": "chat.completion.chunk",
            "created": created,
            "model": model_id,
            "choices": [{"index": 0, "delta": {}, "finish_reason": "tool_calls"}],
        })
    else:
        text = str(message.get("content") or "")
        midpoint = max(1, len(text) // 2)
        part1, part2 = text[:midpoint], text[midpoint:]
        chunks.append({
            "id": completion_id,
            "object": "chat.completion.chunk",
            "created": created,
            "model": model_id,
            "choices": [{"index": 0, "delta": {"role": "assistant", "content": part1}, "finish_reason": None}],
        })
        if part2:
            chunks.append({
                "id": completion_id,
                "object": "chat.completion.chunk",
                "created": created,
                "model": model_id,
                "choices": [{"index": 0, "delta": {"content": part2}, "finish_reason": None}],
            })
        chunks.append({
            "id": completion_id,
            "object": "chat.completion.chunk",
            "created": created,
            "model": model_id,
            "choices": [{"index": 0, "delta": {}, "finish_reason": "stop"}],
        })

    lines = [f"data: {json.dumps(chunk, ensure_ascii=False)}\n\n" for chunk in chunks]
    lines.append("data: [DONE]\n\n")
    return lines


def wrap_provider_text(protocol: str, model_id: str, text: str) -> dict[str, Any]:
    if protocol == "openai":
        return build_openai_completion(model_id, {"role": "assistant", "content": text})
    if protocol == "gemini":
        return {
            "candidates": [
                {
                    "content": {
                        "role": "model",
                        "parts": [{"text": text}],
                    },
                    "finishReason": "STOP",
                }
            ],
            "modelVersion": model_id,
        }
    if protocol == "anthropic":
        return {
            "id": f"msg_fake_{int(time.time() * 1000)}",
            "type": "message",
            "role": "assistant",
            "model": model_id,
            "content": [{"type": "text", "text": text}],
            "stop_reason": "end_turn",
        }
    if protocol == "ollama":
        return {
            "model": model_id,
            "created_at": "2026-11-27T00:00:00Z",
            "message": {"role": "assistant", "content": text},
            "done": True,
        }
    raise ValueError(f"Unsupported protocol: {protocol}")


class FakeProviderRequestHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    @property
    def state(self) -> FakeProviderState:
        return self.server.state  # type: ignore[attr-defined]

    def log_message(self, fmt: str, *args: Any) -> None:
        pass

    def _send_json(self, status_code: int, payload: Any) -> None:
        encoded = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status_code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(encoded)))
        self.end_headers()
        self.wfile.write(encoded)

    def _send_sse(self, lines: list[str]) -> None:
        payload = "".join(lines).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream; charset=utf-8")
        self.send_header("Cache-Control", "no-cache")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def _read_chunked_body(self) -> bytes:
        chunks: list[bytes] = []
        while True:
            size_line = self.rfile.readline()
            if not size_line:
                break
            size_str = size_line.strip().split(b";", 1)[0]
            if not size_str:
                continue
            chunk_size = int(size_str, 16)
            if chunk_size == 0:
                while True:
                    trailer = self.rfile.readline()
                    if not trailer or trailer in (b"\r\n", b"\n"):
                        break
                break
            chunks.append(self.rfile.read(chunk_size))
            self.rfile.read(2)  # consume trailing \r\n
        return b"".join(chunks)

    def _read_json_body(self) -> dict[str, Any]:
        transfer_encoding = (self.headers.get("Transfer-Encoding") or "").lower()
        if "chunked" in transfer_encoding:
            raw = self._read_chunked_body() or b"{}"
        else:
            length_header = self.headers.get("Content-Length", "0")
            length = int(length_header) if length_header.isdigit() else 0
            raw = self.rfile.read(length) if length > 0 else b"{}"
        if not raw:
            return {}
        parsed = json.loads(raw.decode("utf-8"))
        return parsed if isinstance(parsed, dict) else {}

    def do_GET(self) -> None:
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path

        if path == "/health":
            self._send_json(200, {"status": "ok", "service": "fake-provider", "scenarios": len(self.state.scenarios)})
            return
        if path in ("/v1/models", "/models"):
            self._send_json(200, {
                "object": "list",
                "data": [
                    {"id": "fake-vision-v1", "object": "model", "owned_by": "fake-provider"},
                    {"id": "fake-agent-v1", "object": "model", "owned_by": "fake-provider"},
                ],
            })
            return
        if path == "/_debug/scenarios":
            self._send_json(200, {"scenarios": self.state.get_scenario_list()})
            return
        if path == "/_debug/requests":
            reqs = self.state.get_requests()
            self._send_json(200, {"count": len(reqs), "requests": reqs})
            return

        self._send_json(404, {"error": {"message": f"Not found: {path}"}})

    def do_POST(self) -> None:
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path

        if path == "/_debug/reset":
            cleared = self.state.reset_requests()
            self.state.reload()
            self._send_json(200, {"clearedRequests": cleared, "reloadedScenarios": len(self.state.scenarios)})
            return

        try:
            body = self._read_json_body()
        except Exception as ex:
            self._send_json(400, {"error": {"message": f"Invalid JSON body: {ex}"}})
            return

        if path in ("/v1/chat/completions", "/chat/completions"):
            self._handle_chat("openai", body, path)
            return
        if re.fullmatch(r"(?:/v1beta)?/models/[^/]+:generateContent", path):
            model_segment = path.rsplit("/models/", 1)[-1].split(":generateContent", 1)[0]
            body.setdefault("model", model_segment)
            self._handle_chat("gemini", body, path)
            return
        if path in ("/v1/messages", "/messages"):
            self._handle_chat("anthropic", body, path)
            return
        if path == "/api/chat":
            self._handle_chat("ollama", body, path)
            return

        self._send_json(404, {"error": {"message": f"Not found: {path}"}})

    def _handle_chat(self, protocol: str, body: dict[str, Any], path: str) -> None:
        model_id = str(body.get("model") or "fake-vision-v1")
        header_filename = self.headers.get("X-ERP-Source-Filename")
        has_tools = protocol == "openai" and isinstance(body.get("tools"), list) and len(body.get("tools")) > 0
        decoded_images, text_parts, messages = extract_protocol_inputs(protocol, body)
        scenario_key, match_reason, detected_path = self.state.resolve_scenario(
            header_filename, decoded_images, text_parts, has_tools=has_tools
        )

        image_summaries = [
            {
                "bytes": len(img),
                "sha256": hashlib.sha256(img).hexdigest()[:16],
                "pngFixtureTag": extract_png_fixture_name(img),
            }
            for img in decoded_images
        ]

        log_entry = {
            "timestamp": time.strftime("%Y-%m-%dT%H:%M:%S"),
            "protocol": protocol,
            "path": path,
            "model": model_id,
            "headerFilename": urllib.parse.unquote(header_filename) if header_filename else None,
            "matchedScenario": scenario_key,
            "matchReason": match_reason,
            "detectedPath": detected_path,
            "imageCount": len(decoded_images),
            "images": image_summaries,
            "hasTools": has_tools,
            "stream": bool(body.get("stream")),
        }
        self.state.record_request(log_entry)

        # Ping probe (used by /erp/ai/model-config/test)
        if scenario_key == "__ping__":
            reply_text = "pong (fake-provider)"
            if protocol == "openai" and body.get("stream"):
                self._send_sse(build_openai_sse_chunks(model_id, {"role": "assistant", "content": reply_text}))
            else:
                self._send_json(200, wrap_provider_text(protocol, model_id, reply_text))
            return

        scenario_cfg = self.state.scenarios.get(scenario_key or "", {})
        kind = scenario_cfg.get("kind")

        # Fault scenarios
        if kind == "fault":
            fault = scenario_cfg.get("fault") or {}
            mode = fault.get("mode")
            if mode == "http_error":
                status_code = int(fault.get("statusCode", 500))
                self._send_json(status_code, {
                    "error": {
                        "message": fault.get("message", "simulated provider error"),
                        "type": "server_error",
                        "scenario": scenario_key,
                    }
                })
                return
            if mode == "bad_json":
                bad_text = str(fault.get("text", "抱歉，图片模糊无法识别有效字段"))
                if protocol == "openai" and body.get("stream"):
                    self._send_sse(build_openai_sse_chunks(model_id, {"role": "assistant", "content": bad_text}))
                else:
                    self._send_json(200, wrap_provider_text(protocol, model_id, bad_text))
                return
            if mode == "timeout":
                delay = self.state.timeout_delay_override
                if delay is None:
                    delay = float(fault.get("delaySeconds", 3.0))
                if delay > 0:
                    time.sleep(delay)
                intent = detect_prompt_intent("\n".join(text_parts))
                fallback_key = "purchase_ok" if intent == "purchase" else "reimburse_ok"
                scenario_key = fallback_key
                scenario_cfg = self.state.scenarios.get(fallback_key, {})

        # Mode B: OpenAI Gateway / Playground Tool-Calling flow
        if has_tools:
            msg = plan_gateway_turn(scenario_key or "__menu_0__", scenario_cfg, messages, detected_path)
            if body.get("stream"):
                self._send_sse(build_openai_sse_chunks(model_id, msg))
            else:
                self._send_json(200, build_openai_completion(model_id, msg))
            return

        # Mode A: Vision OCR / Direct Chat JSON output
        vision_payload = scenario_cfg.get("vision")
        if vision_payload is None:
            intent = detect_prompt_intent("\n".join(text_parts))
            fallback_key = "purchase_ok" if intent == "purchase" else "reimburse_ok"
            vision_payload = (self.state.scenarios.get(fallback_key) or {}).get("vision", {})

        json_text = json.dumps(vision_payload, ensure_ascii=False, indent=2)
        if protocol == "openai" and body.get("stream"):
            self._send_sse(build_openai_sse_chunks(model_id, {"role": "assistant", "content": json_text}))
        else:
            self._send_json(200, wrap_provider_text(protocol, model_id, json_text))


class FakeProviderServer(ThreadingHTTPServer):
    allow_reuse_address = True

    def __init__(self, server_address: tuple[str, int], state: FakeProviderState) -> None:
        self.state = state
        super().__init__(server_address, FakeProviderRequestHandler)


def create_server(
    host: str = "127.0.0.1",
    port: int = 18080,
    scenarios_path: Path = DEFAULT_SCENARIOS_PATH,
    fixtures_dir: Path = DEFAULT_FIXTURES_DIR,
    timeout_delay_override: float | None = None,
) -> FakeProviderServer:
    state = FakeProviderState(
        scenarios_path=scenarios_path,
        fixtures_dir=fixtures_dir,
        timeout_delay_override=timeout_delay_override,
    )
    return FakeProviderServer((host, port), state)


def main() -> None:
    parser = argparse.ArgumentParser(description="Start ERP fake-provider test server")
    parser.add_argument("--host", default=os.environ.get("FAKE_PROVIDER_HOST", "127.0.0.1"))
    parser.add_argument("--port", type=int, default=int(os.environ.get("FAKE_PROVIDER_PORT", "18080")))
    parser.add_argument("--scenarios", default=str(DEFAULT_SCENARIOS_PATH))
    parser.add_argument("--fixtures", default=str(DEFAULT_FIXTURES_DIR))
    args = parser.parse_args()

    delay_env = os.environ.get("FAKE_PROVIDER_TIMEOUT_DELAY")
    timeout_override = float(delay_env) if delay_env else None

    server = create_server(
        host=args.host,
        port=args.port,
        scenarios_path=Path(args.scenarios),
        fixtures_dir=Path(args.fixtures),
        timeout_delay_override=timeout_override,
    )
    bound_host, bound_port = server.server_address
    print(
        f"fake-provider listening on http://{bound_host}:{bound_port} "
        f"(scenarios={len(server.state.scenarios)}, fixtures_sha256={len(server.state.sha256_to_scenario)})",
        flush=True,
    )
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopping fake-provider...", flush=True)
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
