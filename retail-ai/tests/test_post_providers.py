import json
import sys
import tempfile
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.post_providers import (
    load_settings,
    openai_compatible_writer,
    parse_settings,
)
from retail_ai.post_writer import WriterError

GOOD_KEY = "test-key-good-1234"


class FakeProvider(BaseHTTPRequestHandler):
    """Answers like an OpenAI-compatible API and rejects any other key."""

    def do_POST(self):
        self.rfile.read(int(self.headers["Content-Length"]))
        if self.headers["Authorization"] == f"Bearer {GOOD_KEY}":
            status, body = 200, {"choices": [{"message": {"content": '{"ok": true}'}}]}
        else:
            status, body = 401, {"error": {"message": "invalid key"}}
        data = json.dumps(body).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *args):
        pass


class EnvFileTests(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.path = Path(temporary.name) / ".env"

    def write(self, text: str) -> None:
        self.path.write_text(text, encoding="utf-8")

    def test_reads_key_address_and_model(self):
        self.write(
            "# ghi chú\n"
            f'AI_API_KEY="{GOOD_KEY}"\n'
            "AI_BASE_URL=https://example.org/v1/\n"
            "AI_MODEL=occ/claude-haiku-5-5\n"
        )
        settings = load_settings(self.path, {})
        self.assertEqual(
            (settings.provider, settings.api_key, settings.base_url, settings.model),
            ("other", GOOD_KEY, "https://example.org/v1", "occ/claude-haiku-5-5"),
        )

    def test_environment_variables_override_the_file(self):
        self.write(f"AI_API_KEY={GOOD_KEY}\nAI_PROVIDER=gemini\n")
        settings = load_settings(self.path, {"AI_MODEL": "another-model"})
        self.assertEqual(settings.model, "another-model")

    def test_no_file_or_empty_key_means_no_ai(self):
        self.assertIsNone(load_settings(self.path, {}))
        self.write((PROJECT_ROOT / ".env.example").read_text(encoding="utf-8"))
        self.assertIsNone(load_settings(self.path, {}))

    def test_wrong_values_are_reported(self):
        base = {"provider": "other", "api_key": GOOD_KEY, "model": "m"}
        for bad in (
            {**base, "base_url": "http://example.org/v1"},  # key sent unencrypted
            {**base, "base_url": ""},
            {**base, "base_url": "https://example.org/v1", "api_key": "co dau cach"},
            {**base, "provider": "khong_co"},
        ):
            with self.assertRaises(ValueError, msg=bad):
                parse_settings(bad)


class ProviderCallTests(unittest.TestCase):
    def setUp(self) -> None:
        server = ThreadingHTTPServer(("127.0.0.1", 0), FakeProvider)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        self.url = f"http://127.0.0.1:{server.server_port}"

    def writer(self, key: str):
        return openai_compatible_writer(parse_settings(
            {"provider": "other", "api_key": key, "model": "m", "base_url": self.url}
        ))

    def test_good_key_connects(self):
        self.writer(GOOD_KEY).ping()

    def test_wrong_key_gives_a_readable_error_without_the_key(self):
        with self.assertRaisesRegex(WriterError, "API key không đúng") as caught:
            self.writer("test-key-wrong").ping()
        self.assertNotIn("test-key-wrong", str(caught.exception))


if __name__ == "__main__":
    unittest.main()
