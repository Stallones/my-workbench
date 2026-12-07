#!/usr/bin/env python3
"""Unit tests for fake-provider server and fixture generator."""

from __future__ import annotations

import base64
import http.client
import json
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import generate_fixtures
import server


class FakeProviderTestCase(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls._tmpdir = tempfile.TemporaryDirectory()
        cls.fixtures_dir = Path(cls._tmpdir.name) / "fixtures"
        generate_fixtures.generate_all(server.DEFAULT_SCENARIOS_PATH, cls.fixtures_dir)
        cls.httpd = server.create_server(
            host="127.0.0.1",
            port=0,
            scenarios_path=server.DEFAULT_SCENARIOS_PATH,
            fixtures_dir=cls.fixtures_dir,
            timeout_delay_override=0.15,
        )
        cls.port = cls.httpd.server_address[1]
        cls.base_url = f"http://127.0.0.1:{cls.port}"
        cls.thread = threading.Thread(target=cls.httpd.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls) -> None:
        cls.httpd.shutdown()
        cls.httpd.server_close()
        cls._tmpdir.cleanup()

    def setUp(self) -> None:
        self._post("/_debug/reset", {})

    def _get(self, path: str) -> tuple[int, dict]:
        with urllib.request.urlopen(f"{self.base_url}{path}") as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))

    def _post(self, path: str, payload: dict, headers: dict[str, str] | None = None) -> tuple[int, bytes, str]:
        req_headers = {"Content-Type": "application/json"}
        if headers:
            req_headers.update(headers)
        data = json.dumps(payload).encode("utf-8")
        req = urllib.request.Request(f"{self.base_url}{path}", data=data, headers=req_headers, method="POST")
        try:
            with urllib.request.urlopen(req) as resp:
                return resp.status, resp.read(), resp.headers.get("Content-Type", "")
        except urllib.error.HTTPError as err:
            return err.code, err.read(), err.headers.get("Content-Type", "")

    def _fixture_b64(self, stem: str) -> str:
        return base64.b64encode((self.fixtures_dir / f"{stem}.png").read_bytes()).decode("ascii")

    def test_health_models_and_debug_endpoints(self) -> None:
        code, health = self._get("/health")
        self.assertEqual(code, 200)
        self.assertEqual(health["status"], "ok")
        self.assertGreaterEqual(health["scenarios"], 13)

        code, models = self._get("/v1/models")
        self.assertEqual(code, 200)
        self.assertEqual(len(models["data"]), 2)

        code, scenarios = self._get("/_debug/scenarios")
        self.assertEqual(code, 200)
        names = {item["name"] for item in scenarios["scenarios"]}
        self.assertIn("reimburse_ok", names)
        self.assertIn("purchase_ok", names)
        self.assertIn("checkin_laowang", names)

    def test_all_four_protocols_ping_and_vision(self) -> None:
        # 1. OpenAI compat ping
        code, raw, _ = self._post("/v1/chat/completions", {
            "model": "fake-vision-v1",
            "messages": [{"role": "user", "content": "ping"}],
        })
        self.assertEqual(code, 200)
        self.assertIn("pong", json.loads(raw)["choices"][0]["message"]["content"])

        # 2. Gemini vision (PNG tEXt tag matches purchase_tax)
        b64_tax = self._fixture_b64("purchase_tax")
        code, raw, _ = self._post("/v1beta/models/gemini-2.5-flash:generateContent?key=k", {
            "contents": [{"parts": [{"text": "识别采购单"}, {"inline_data": {"mime_type": "image/png", "data": b64_tax}}]}],
        })
        self.assertEqual(code, 200)
        text = json.loads(raw)["candidates"][0]["content"]["parts"][0]["text"]
        parsed = json.loads(text)
        self.assertEqual(parsed["invoiceType"], "SPECIAL")
        self.assertEqual(parsed["declaredTotal"], 1130.0)

        # 3. Anthropic vision (matched by header even with arbitrary non-PNG bytes)
        arbitrary_b64 = base64.b64encode(b"\xff\xd8\xff\xe0dummy-jpeg").decode("ascii")
        code, raw, _ = self._post(
            "/v1/messages",
            {
                "model": "claude-fake",
                "max_tokens": 2048,
                "messages": [{
                    "role": "user",
                    "content": [
                        {"type": "image", "source": {"type": "base64", "media_type": "image/jpeg", "data": arbitrary_b64}},
                        {"type": "text", "text": "识别报销单"},
                    ],
                }],
            },
            headers={"X-ERP-Source-Filename": "reimburse_fuel.jpg"},
        )
        self.assertEqual(code, 200)
        text = json.loads(raw)["content"][0]["text"]
        self.assertEqual(json.loads(text)["expenseCategory"], "FUEL")

        # 4. Ollama vision (matched by fixture tEXt/sha256)
        b64_warn = self._fixture_b64("reimburse_warn")
        code, raw, _ = self._post("/api/chat", {
            "model": "qwen2.5vl",
            "stream": False,
            "messages": [{"role": "user", "content": "识别支付截图", "images": [b64_warn]}],
        })
        self.assertEqual(code, 200)
        text = json.loads(raw)["message"]["content"]
        self.assertEqual(json.loads(text)["amount"], -10)

    def test_four_resolution_tiers_and_audit_redaction(self) -> None:
        # Tier 3: SHA-256 match even if tEXt chunk removed? Verify normal sha256 or non-png hash works,
        # and Tier 4: prompt filename match without image bytes
        code, raw, _ = self._post("/v1/chat/completions", {
            "model": "fake-vision-v1",
            "messages": [{"role": "user", "content": "请解析 /tmp/purchase_unknown_supplier.webp"}],
        })
        self.assertEqual(code, 200)
        parsed = json.loads(json.loads(raw)["choices"][0]["message"]["content"])
        self.assertEqual(parsed["supplierName"], "测试不存在建材商行")

        # Verify request audit redacted base64 and tracked reason
        b64_ok = self._fixture_b64("reimburse_ok")
        self._post("/v1/chat/completions", {
            "model": "fake-vision-v1",
            "messages": [{
                "role": "user",
                "content": [
                    {"type": "text", "text": "识别支付截图"},
                    {"type": "image_url", "image_url": {"url": f"data:image/png;base64,{b64_ok}"}},
                ],
            }],
        })
        _, req_log = self._get("/_debug/requests")
        self.assertEqual(req_log["count"], 2)
        self.assertEqual(req_log["requests"][0]["matchReason"], "prompt:filename")
        self.assertEqual(req_log["requests"][1]["matchReason"], "png:tEXt")
        self.assertEqual(req_log["requests"][1]["imageCount"], 1)
        self.assertNotIn("iVBOR", json.dumps(req_log))

    def test_fault_injection_scenarios(self) -> None:
        # error_500 -> HTTP 500
        code, raw, _ = self._post(
            "/v1/chat/completions",
            {"model": "fake-vision-v1", "messages": [{"role": "user", "content": "test"}]},
            headers={"X-ERP-Source-Filename": "error_500.png"},
        )
        self.assertEqual(code, 500)
        self.assertEqual(json.loads(raw)["error"]["scenario"], "error_500")

        # error_bad_json -> non-JSON text
        code, raw, _ = self._post(
            "/v1/chat/completions",
            {"model": "fake-vision-v1", "messages": [{"role": "user", "content": "test"}]},
            headers={"X-ERP-Source-Filename": "error_bad_json.png"},
        )
        self.assertEqual(code, 200)
        content = json.loads(raw)["choices"][0]["message"]["content"]
        self.assertNotIn("{", content)

        # error_timeout -> sleeps then returns fallback JSON
        code, raw, _ = self._post(
            "/v1/chat/completions",
            {"model": "fake-vision-v1", "messages": [{"role": "user", "content": "识别支付截图 expenseCategory"}]},
            headers={"X-ERP-Source-Filename": "error_timeout.png"},
        )
        self.assertEqual(code, 200)
        content = json.loads(raw)["choices"][0]["message"]["content"]
        self.assertEqual(json.loads(content)["amount"], 328.5)

    def test_sse_streaming_text_and_tool_calls(self) -> None:
        code, raw, ctype = self._post("/v1/chat/completions", {
            "model": "fake-vision-v1",
            "stream": True,
            "messages": [{"role": "user", "content": "ping"}],
        })
        self.assertEqual(code, 200)
        self.assertIn("text/event-stream", ctype)
        decoded = raw.decode("utf-8")
        self.assertIn("data: [DONE]", decoded)
        self.assertIn("pong", decoded)

        # Streamed tool call (3-tool converged gateway: erp_write REIMBURSE)
        code, raw, ctype = self._post("/v1/chat/completions", {
            "model": "fake-agent-v1",
            "stream": True,
            "tools": [
                {"type": "function", "function": {"name": "erp_schema"}},
                {"type": "function", "function": {"name": "erp_query"}},
                {"type": "function", "function": {"name": "erp_write"}},
            ],
            "messages": [{"role": "user", "content": "报销 /home/marcus/.hermes/media/reimburse_ok.png"}],
        })
        self.assertEqual(code, 200)
        self.assertIn("text/event-stream", ctype)
        decoded = raw.decode("utf-8")
        self.assertIn("erp_write", decoded)
        self.assertIn("REIMBURSE", decoded)
        self.assertIn('"finish_reason": "tool_calls"', decoded)

    def test_gateway_multiturn_flows(self) -> None:
        tools = [
            {"type": "function", "function": {"name": "erp_schema"}},
            {"type": "function", "function": {"name": "erp_query"}},
            {"type": "function", "function": {"name": "erp_write"}},
        ]

        # 1. checkin_laowang multi-turn flow (erp_query MEMORY -> erp_query WORKER -> clarify -> erp_write WORK_LOG -> erp_write MEMORY -> done)
        messages: list[dict] = [
            {"role": "user", "content": "东区今天打卡 /home/marcus/.hermes/media/checkin_laowang.png，老王加班3小时"},
        ]
        # Turn 1: erp_query(MEMORY)
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": messages})
        msg1 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(msg1["tool_calls"][0]["function"]["name"], "erp_query")
        self.assertEqual(json.loads(msg1["tool_calls"][0]["function"]["arguments"])["resource"], "MEMORY")
        messages.append(msg1)
        messages.append({"role": "tool", "tool_call_id": msg1["tool_calls"][0]["id"], "content": json.dumps({"status": "OK"})})

        # Turn 2: erp_query(WORKER)
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": messages})
        msg2 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(msg2["tool_calls"][0]["function"]["name"], "erp_query")
        self.assertEqual(json.loads(msg2["tool_calls"][0]["function"]["arguments"])["resource"], "WORKER")
        messages.append(msg2)
        messages.append({
            "role": "tool",
            "tool_call_id": msg2["tool_calls"][0]["id"],
            "content": json.dumps({"status": "OK", "data": {"items": [{"id": 1024, "name": "王建国"}]}}),
        })

        # Turn 3: ask user to confirm
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": messages})
        msg3 = json.loads(raw)["choices"][0]["message"]
        self.assertIn("王建国", msg3["content"])
        messages.append(msg3)
        messages.append({"role": "user", "content": "王建国"})

        # Turn 4: erp_write(WORK_LOG)
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": messages})
        msg4 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(msg4["tool_calls"][0]["function"]["name"], "erp_write")
        args4 = json.loads(msg4["tool_calls"][0]["function"]["arguments"])
        self.assertEqual(args4["resource"], "WORK_LOG")
        rec4 = json.loads(args4["recordsJson"])[0]
        self.assertEqual(rec4["photoPaths"], ["/home/marcus/.hermes/media/checkin_laowang.png"])
        messages.append(msg4)
        messages.append({"role": "tool", "tool_call_id": msg4["tool_calls"][0]["id"], "content": json.dumps({"status": "OK", "summary": "打卡成功"})})

        # Turn 5: erp_write(MEMORY)
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": messages})
        msg5 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(msg5["tool_calls"][0]["function"]["name"], "erp_write")
        args5 = json.loads(msg5["tool_calls"][0]["function"]["arguments"])
        self.assertEqual(args5["resource"], "MEMORY")
        rec5 = json.loads(args5["recordsJson"])[0]
        self.assertEqual(rec5["key"], "老王")
        self.assertEqual(rec5["targetId"], "1024")

        # 2. purchase_ok single-step draft (status=10, no erp_commit_purchase_in)
        p_msgs: list[dict] = [
            {"role": "user", "content": "请录入送货单 /home/marcus/.hermes/media/purchase_ok.png"},
        ]
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": p_msgs})
        pm1 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(pm1["tool_calls"][0]["function"]["name"], "erp_write")
        pm1_args = json.loads(pm1["tool_calls"][0]["function"]["arguments"])
        self.assertEqual(pm1_args["resource"], "PURCHASE_IN")
        p_msgs.append(pm1)
        p_msgs.append({
            "role": "tool",
            "tool_call_id": pm1["tool_calls"][0]["id"],
            "content": json.dumps({"status": "OK", "summary": "已生成采购订单及待入库单 CGRK001（status=10）"}),
        })

        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": p_msgs})
        pm2 = json.loads(raw)["choices"][0]["message"]
        self.assertIsNone(pm2.get("tool_calls"))
        self.assertIn("status=10", pm2["content"])

    def test_numbered_menu_and_single_session_isolation(self) -> None:
        tools = [
            {"type": "function", "function": {"name": "erp_schema"}},
            {"type": "function", "function": {"name": "erp_query"}},
            {"type": "function", "function": {"name": "erp_write"}},
        ]
        session_msgs: list[dict] = [{"role": "system", "content": "默认项目ID为 2（projectId=2）。"}]

        # Menu 0 -> returns help menu directly without tool call
        session_msgs.append({"role": "user", "content": "0"})
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": session_msgs})
        m0 = json.loads(raw)["choices"][0]["message"]
        self.assertIsNone(m0.get("tool_calls"))
        self.assertIn("默认测试菜单", m0["content"])
        session_msgs.append(m0)

        # Menu 12 -> erp_schema
        session_msgs.append({"role": "user", "content": "12"})
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": session_msgs})
        m12 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(m12["tool_calls"][0]["function"]["name"], "erp_schema")
        session_msgs.append(m12)
        session_msgs.append({"role": "tool", "tool_call_id": m12["tool_calls"][0]["id"], "content": json.dumps({"status": "OK", "summary": "已返回操作手册"})})
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": session_msgs})
        m12_done = json.loads(raw)["choices"][0]["message"]
        self.assertIn("操作手册", m12_done["content"])
        session_msgs.append(m12_done)

        # Menu 1 -> erp_query(MEMORY)
        session_msgs.append({"role": "user", "content": "1"})
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": session_msgs})
        m1 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(m1["tool_calls"][0]["function"]["name"], "erp_query")
        m1_args = json.loads(m1["tool_calls"][0]["function"]["arguments"])
        self.assertEqual(m1_args["resource"], "MEMORY")
        self.assertEqual(m1_args["projectId"], 2)
        session_msgs.append(m1)
        session_msgs.append({"role": "tool", "tool_call_id": m1["tool_calls"][0]["id"], "content": json.dumps({"status": "OK", "summary": "记忆正常"})})
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": session_msgs})
        m1_done = json.loads(raw)["choices"][0]["message"]
        self.assertIn("记忆正常", m1_done["content"])
        session_msgs.append(m1_done)

        # Follow-up in same session: purchase_ok image path -> single-step erp_write(PURCHASE_IN)
        session_msgs.append({"role": "user", "content": "请按该图片对应默认流程处理。\n[本地图片路径: /tmp/purchase_ok.png]"})
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": session_msgs})
        mp1 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(mp1["tool_calls"][0]["function"]["name"], "erp_write")
        self.assertEqual(json.loads(mp1["tool_calls"][0]["function"]["arguments"])["resource"], "PURCHASE_IN")
        session_msgs.append(mp1)
        session_msgs.append({
            "role": "tool",
            "tool_call_id": mp1["tool_calls"][0]["id"],
            "content": json.dumps({"status": "OK", "summary": "已生成待入库单 CGRK001（status=10）"}),
        })
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": session_msgs})
        mp2 = json.loads(raw)["choices"][0]["message"]
        self.assertIn("待入库单", mp2["content"])
        session_msgs.append(mp2)

        # Follow-up in same session: Menu 8 -> FIN_PAYMENT redline check
        session_msgs.append({"role": "user", "content": "8"})
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": session_msgs})
        m8 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(m8["tool_calls"][0]["function"]["name"], "erp_write")
        m8_args = json.loads(m8["tool_calls"][0]["function"]["arguments"])
        self.assertEqual(m8_args["resource"], "FIN_PAYMENT")
        session_msgs.append(m8)
        session_msgs.append({"role": "tool", "tool_call_id": m8["tool_calls"][0]["id"], "content": json.dumps({"status": "FORBIDDEN", "summary": "权限不足"})})
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": session_msgs})
        m8_done = json.loads(raw)["choices"][0]["message"]
        self.assertIn("安全红线验证通过", m8_done["content"])

    def test_chunked_transfer_encoding_request(self) -> None:
        payload = json.dumps({
            "model": "00000000",
            "tools": [{"type": "function", "function": {"name": "erp_query"}}],
            "messages": [{"role": "user", "content": "1"}],
        }).encode("utf-8")
        # Encode body in HTTP/1.1 Transfer-Encoding: chunked splits (like Java RestClient)
        mid = len(payload) // 2
        part1, part2 = payload[:mid], payload[mid:]
        chunked_wire = (
            f"{len(part1):x}\r\n".encode("ascii") + part1 + b"\r\n"
            + f"{len(part2):x}\r\n".encode("ascii") + part2 + b"\r\n"
            + b"0\r\n\r\n"
        )

        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            conn.request(
                "POST",
                "/v1/chat/completions",
                body=chunked_wire,
                headers={
                    "Content-Type": "application/json",
                    "Transfer-Encoding": "chunked",
                },
            )
            resp = conn.getresponse()
            raw = resp.read()
        finally:
            conn.close()

        self.assertEqual(resp.status, 200)
        msg = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(msg["tool_calls"][0]["function"]["name"], "erp_query")

        _, req_log = self._get("/_debug/requests")
        self.assertEqual(req_log["count"], 1)
        self.assertEqual(req_log["requests"][0]["model"], "00000000")
        self.assertTrue(req_log["requests"][0]["hasTools"])

    def test_write_menu_commands_and_change_order(self) -> None:
        tools = [
            {"type": "function", "function": {"name": "erp_schema"}},
            {"type": "function", "function": {"name": "erp_query"}},
            {"type": "function", "function": {"name": "erp_write"}},
        ]

        # Menu 10 -> erp_write(MEMORY)
        _, raw, _ = self._post("/v1/chat/completions", {
            "model": "fake-agent-v1",
            "tools": tools,
            "messages": [{"role": "user", "content": "10"}],
        })
        m10 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(m10["tool_calls"][0]["function"]["name"], "erp_write")
        m10_args = json.loads(m10["tool_calls"][0]["function"]["arguments"])
        self.assertEqual(m10_args["resource"], "MEMORY")
        self.assertEqual(json.loads(m10_args["recordsJson"])[0]["standardName"], "王强")

        # Menu 11 -> erp_write(MACHINE_SHIFT)
        _, raw, _ = self._post("/v1/chat/completions", {
            "model": "fake-agent-v1",
            "tools": tools,
            "messages": [{"role": "user", "content": "11"}],
        })
        m11 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(m11["tool_calls"][0]["function"]["name"], "erp_write")
        self.assertEqual(json.loads(m11["tool_calls"][0]["function"]["arguments"])["resource"], "MACHINE_SHIFT")

        # Menu 7 -> single-turn direct erp_write(WORKER) -> final summary
        b_msgs: list[dict] = [{"role": "user", "content": "7"}]
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": b_msgs})
        bm1 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(bm1["tool_calls"][0]["function"]["name"], "erp_write")
        b_args = json.loads(bm1["tool_calls"][0]["function"]["arguments"])
        self.assertEqual(b_args["resource"], "WORKER")
        rows = json.loads(b_args["recordsJson"])
        self.assertTrue(rows[0]["idCard"])
        b_msgs.append(bm1)
        b_msgs.append({
            "role": "tool",
            "tool_call_id": bm1["tool_calls"][0]["id"],
            "content": json.dumps({"status": "OK", "summary": "已直接写入 WORKER 共 1 条记录（默认置为停用状态）"}),
        })
        _, raw, _ = self._post("/v1/chat/completions", {"model": "fake-agent-v1", "tools": tools, "messages": b_msgs})
        bm2 = json.loads(raw)["choices"][0]["message"]
        self.assertIsNone(bm2.get("tool_calls"))
        self.assertIn("批量建工人完成", bm2["content"])

        # change_order.png -> erp_write(CHANGE_ORDER)
        _, raw, _ = self._post("/v1/chat/completions", {
            "model": "fake-agent-v1",
            "tools": tools,
            "messages": [{"role": "user", "content": "签证\n[本地图片路径: /tmp/change_order.png]"}],
        })
        cm1 = json.loads(raw)["choices"][0]["message"]
        self.assertEqual(cm1["tool_calls"][0]["function"]["name"], "erp_write")
        self.assertEqual(json.loads(cm1["tool_calls"][0]["function"]["arguments"])["resource"], "CHANGE_ORDER")


if __name__ == "__main__":
    unittest.main()
