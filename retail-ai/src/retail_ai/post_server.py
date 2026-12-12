"""Small local web app for staff: python -m retail_ai.post_server"""

from __future__ import annotations

import argparse
import json
import os
import re
import threading
from dataclasses import asdict
from datetime import date
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from .post_agent import ScanAgent
from .post_facts import LotCatalog
from .post_providers import load_settings, writer_from_settings
from .post_workflow import PostWorkflow
from .post_writer import (
    LlmWriter,
    PostWriter,
    TemplateWriter,
    WriterError,
    claude_writer,
    qwen_writer,
)

ROOT = Path(__file__).resolve().parents[2]
PAGE = Path(__file__).with_name("post_web.html")
ENV_FILE = ROOT / ".env"  # holds the API key; git-ignored
MAX_BODY = 64 * 1024
DRAFT_ACTION = re.compile(r"^/api/drafts/([0-9a-f]+)/(revise|approve)$")
DRAFT_PATH = re.compile(r"^/api/drafts/([0-9a-f]+)$")


def make_handler(workflow: PostWorkflow, agent: ScanAgent | None = None):
    lock = threading.Lock()
    agent = agent or ScanAgent(workflow)

    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            if not self._local_host():
                return
            if self.path == "/":
                self._send(200, PAGE.read_bytes(), "text/html; charset=utf-8")
            elif self.path == "/api/lots":
                lots = workflow.catalog.eligible_lots()
                self._json(200, {
                    "writer": workflow.writer.label,
                    "as_of": workflow.catalog.as_of(),
                    "today": date.today().isoformat(),
                    "presets": workflow.catalog.config["style_presets"],
                    "formats": [
                        {"id": f.format_id, "name": f.name, "summary": f.summary}
                        for f in workflow.formats.values()
                    ],
                    "total": len(lots),
                    "lots": [
                        {**asdict(lot), "display": lot.placeholders()} for lot in lots[:50]
                    ],
                })
            elif self.path == "/api/scan":
                self._json(200, {"job": agent.snapshot()})
            elif match := DRAFT_PATH.match(self.path):
                draft = workflow.drafts.get(match.group(1))
                if draft is None:
                    self._json(404, {"error": "Không tìm thấy bài nháp"})
                else:
                    self._json(200, draft.to_dict())
            else:
                self._json(404, {"error": "Không có trang này"})

        def do_POST(self):
            if not self._local_host():
                return
            # Requiring JSON stops other websites from posting forms to this server.
            if self.headers.get_content_type() != "application/json":
                return self._json(415, {"error": "Cần gửi JSON"})
            try:
                length = int(self.headers.get("Content-Length", "0"))
                if not 0 <= length <= MAX_BODY:
                    return self._json(413, {"error": "Nội dung quá dài"})
                body = json.loads(self.rfile.read(length) or b"{}")
                if not isinstance(body, dict):
                    raise ValueError("Dữ liệu không hợp lệ")
                with lock:
                    payload = self._route(body)
                if payload is None:
                    return self._json(404, {"error": "Không có chức năng này"})
                self._json(200, payload)
            except WriterError as exc:
                self._json(502, {"error": str(exc)})
            except (ValueError, KeyError, TypeError) as exc:
                self._json(400, {"error": str(exc)})

        def _route(self, body: dict):
            if self.path == "/api/drafts":
                return workflow.create(
                    str(body["lot_id"]),
                    str(body.get("style", "")),
                    str(body.get("format", "")),
                ).to_dict()
            if self.path == "/api/scan":
                return {"job": agent.start(
                    str(body.get("style", "")), str(body.get("format", ""))
                )}
            match = DRAFT_ACTION.match(self.path)
            if not match:
                return None
            draft_id, action = match.groups()
            number = None if body.get("version") is None else int(body["version"])
            if action == "revise":
                return workflow.revise(draft_id, str(body.get("message", "")), number).to_dict()
            return workflow.approve(draft_id, number).to_dict()

        def _local_host(self) -> bool:
            host = (self.headers.get("Host") or "").rsplit(":", 1)[0]
            if host in {"127.0.0.1", "localhost"}:
                return True
            self._json(403, {"error": "Chỉ truy cập từ máy này"})
            return False

        def _json(self, status: int, payload: dict) -> None:
            data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self._send(status, data, "application/json; charset=utf-8")

        def _send(self, status: int, data: bytes, content_type: str) -> None:
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

    return Handler


def build_writer(args: argparse.Namespace) -> PostWriter:
    choice = args.writer
    if choice == "auto":
        settings = load_settings(ENV_FILE)
        if settings:
            return writer_from_settings(settings)
        has_key = os.getenv("ANTHROPIC_API_KEY") or os.getenv("ANTHROPIC_AUTH_TOKEN")
        choice = "claude" if has_key else "template"
    if choice == "claude":
        return claude_writer(args.claude_model)
    if choice == "qwen":
        return qwen_writer(args.qwen_url, args.qwen_model)
    return TemplateWriter()


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Trang viết bài quảng cáo hàng cận hạn")
    parser.add_argument("--writer", choices=("auto", "claude", "qwen", "template"), default="auto")
    parser.add_argument("--claude-model", default="claude-opus-5-5")
    parser.add_argument("--qwen-url", default="http://127.0.0.1:18080")
    parser.add_argument("--qwen-model", default="Qwen3-4B-Q5_K_M")
    parser.add_argument("--input", default=str(ROOT / "data" / "generated"))
    parser.add_argument("--output", default=str(ROOT / "data" / "posts"))
    parser.add_argument("--port", type=int, default=8100)
    args = parser.parse_args(argv)
    try:
        writer = build_writer(args)
        catalog = LotCatalog(args.input, ROOT / "config")
    except (WriterError, ValueError) as exc:
        print(f"Lỗi: {exc}")
        return 1
    workflow = PostWorkflow(catalog, writer, args.output)
    as_of, today = catalog.as_of(), date.today().isoformat()
    if as_of != today:
        print(f"Cảnh báo: dữ liệu giả lập tính theo ngày {as_of}, hôm nay là {today}. "
              "Hạn dùng trong bài có thể đã qua; xem README để sinh lại dữ liệu.")
    server = ThreadingHTTPServer(("127.0.0.1", args.port), make_handler(workflow))
    print(f"Người viết: {writer.label}")
    if isinstance(writer, LlmWriter):
        try:
            writer.ping()
            print("Kết nối AI: được")
        except WriterError as exc:
            print(f"Kết nối AI: LỖI - {exc}")
    print(f"Mở trình duyệt tại http://127.0.0.1:{args.port}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
