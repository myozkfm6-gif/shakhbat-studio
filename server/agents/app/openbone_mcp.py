"""عميل MCP بسيط (stdio، JSON-RPC سطر بسطر) لخادم OpenBone الأصلي (@openbone/mcp، رخصة MIT).

الخادم نفسه هو كود OpenBone بدون تعديل، محزوم بملف واحد (openbone-mcp.mjs) ويشتغل بـ Node 20+.
الوكيل يستخدم أدواته الحقيقية (new_project، add_bone، set_keys، render_frame، render_gif …) بدل ما نعيد كتابتها.
ما نحتاج مكتبة mcp لبايثون: البروتوكول على stdio رسائل JSON كل وحدة بسطر.
"""
from __future__ import annotations

import base64
import json
import os
import shutil
import subprocess
import threading
from pathlib import Path
from typing import Any

PROTOCOL = "2025-06-18"


def server_path() -> Path | None:
    """مكان الحزمة: متغير بيئة، أو /opt/shakhbat/openbone، أو بجانب المستودع (للاختبار)."""
    for c in (os.environ.get("OPENBONE_MCP"), "/opt/shakhbat/openbone/openbone-mcp.mjs"):
        if c and Path(c).is_file():
            return Path(c)
    return None


def node_bin() -> str | None:
    for c in (os.environ.get("OPENBONE_NODE"), "/opt/shakhbat/node/bin/node", shutil.which("node")):
        if c and Path(c).is_file():
            return c
    return None


def available() -> bool:
    return server_path() is not None and node_bin() is not None


class McpError(RuntimeError):
    pass


class OpenBoneMcp:
    """جلسة وحدة = عملية خادم وحدة = مشروع مفتوح واحد. استخدمها بـ with حتى تنسكر العملية."""

    def __init__(self, workdir: str | Path, timeout: float = 120.0):
        sp, nb = server_path(), node_bin()
        if not sp or not nb:
            raise McpError("خادم OpenBone MCP مو منصّب (يحتاج Node 20 وملف openbone-mcp.mjs)")
        self.workdir = Path(workdir)
        self.workdir.mkdir(parents=True, exist_ok=True)
        self.timeout = timeout
        self._id = 0
        self._lock = threading.Lock()
        env = {k: v for k, v in os.environ.items() if not any(s in k.upper() for s in ("KEY", "TOKEN", "SECRET", "PASS"))}
        self.proc = subprocess.Popen([nb, str(sp)], cwd=self.workdir, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                     stderr=subprocess.PIPE, text=True, encoding="utf-8", bufsize=1, env=env)
        self._err: list[str] = []
        threading.Thread(target=self._drain, daemon=True).start()
        self.info = self.request("initialize", {"protocolVersion": PROTOCOL, "capabilities": {},
                                                "clientInfo": {"name": "shakhbat-agents", "version": "1"}})
        self.notify("notifications/initialized")
        self._tools: list[dict] | None = None

    def _drain(self):
        for line in self.proc.stderr:  # سجل الخادم (ما يروح للنموذج)
            self._err.append(line.rstrip())
            del self._err[:-50]

    def notify(self, method: str, params: dict | None = None):
        self.proc.stdin.write(json.dumps({"jsonrpc": "2.0", "method": method, "params": params or {}}) + "\n")
        self.proc.stdin.flush()

    def request(self, method: str, params: dict | None = None) -> Any:
        with self._lock:
            self._id += 1
            rid = self._id
            self.proc.stdin.write(json.dumps({"jsonrpc": "2.0", "id": rid, "method": method, "params": params or {}}) + "\n")
            self.proc.stdin.flush()
            result: dict = {}

            def read():
                for line in self.proc.stdout:
                    line = line.strip()
                    if not line:
                        continue
                    try:
                        m = json.loads(line)
                    except ValueError:
                        continue
                    if m.get("id") == rid:
                        result["m"] = m
                        return

            t = threading.Thread(target=read, daemon=True)
            t.start()
            t.join(self.timeout)
            if "m" not in result:
                raise McpError(f"{method}: الخادم ما رد خلال {self.timeout:.0f}ث. {' | '.join(self._err[-3:])}")
            m = result["m"]
            if "error" in m:
                raise McpError(f"{method}: {m['error'].get('message')}")
            return m.get("result")

    def tools(self) -> list[dict]:
        if self._tools is None:
            self._tools = self.request("tools/list").get("tools", [])
        return self._tools

    def call(self, name: str, args: dict | None = None) -> dict:
        """ينادي أداة ويرجع {"ok", "text", "data"(JSON إذا النص JSON), "images":[(mime, bytes)]}."""
        r = self.request("tools/call", {"name": name, "arguments": args or {}})
        texts, images = [], []
        for c in r.get("content", []):
            if c.get("type") == "text":
                texts.append(c.get("text", ""))
            elif c.get("type") == "image":
                images.append((c.get("mimeType", "image/png"), base64.b64decode(c.get("data", ""))))
        text = "\n".join(texts)
        data = None
        try:
            data = json.loads(text)
        except ValueError:
            pass
        ok = not r.get("isError") and not (isinstance(data, dict) and data.get("ok") is False)
        return {"ok": ok, "text": text, "data": data, "images": images}

    def close(self):
        try:
            self.proc.stdin.close()
            self.proc.wait(timeout=5)
        except Exception:
            self.proc.kill()

    def __enter__(self):
        return self

    def __exit__(self, *a):
        self.close()
