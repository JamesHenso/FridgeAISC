import json
import sys
import threading
import unittest
from http.server import ThreadingHTTPServer
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.post_agent import DONE, FAILED, ScanAgent, choose_lots
from retail_ai.post_server import make_handler
from retail_ai.post_writer import DEFAULT_TEMPLATE, TemplateWriter, WriterError, WriterOutput
from test_post_workflow import PostWorkflowTestCase


class FailingWriter:
    label = "failing"

    def write(self, request):
        raise WriterError("API key không đúng")

    def review(self, facts, template):
        return None


class BlockedWriter:
    """Holds every draft until released, so a scan stays running."""

    label = "blocked"

    def __init__(self) -> None:
        self.release = threading.Event()

    def write(self, request):
        self.release.wait(10)
        return WriterOutput(DEFAULT_TEMPLATE)

    def review(self, facts, template):
        return None


class ChooseLotsTests(PostWorkflowTestCase):
    def setUp(self) -> None:
        super().setUp()
        self.lots = self.catalog.eligible_lots()

    def test_most_urgent_then_most_stock_value_first(self):
        chosen = choose_lots(self.lots, 10)
        keys = [(lot.days_left, -lot.quantity * lot.original_price) for lot in chosen]
        self.assertEqual(keys, sorted(keys))
        self.assertEqual(chosen[0].days_left, min(lot.days_left for lot in self.lots))

    def test_one_lot_per_product_and_store_up_to_the_limit(self):
        chosen = choose_lots(self.lots, 7)
        self.assertEqual(len(chosen), 7)
        pairs = [(lot.store_id, lot.product_id) for lot in chosen]
        self.assertEqual(len(pairs), len(set(pairs)))

    def test_lots_with_a_draft_are_skipped(self):
        first = choose_lots(self.lots, 3)
        second = choose_lots(self.lots, 3, frozenset(lot.lot_id for lot in first))
        self.assertFalse({l.lot_id for l in first} & {l.lot_id for l in second})


class ScanAgentTests(PostWorkflowTestCase):
    def agent(self, writer, batch_size=4) -> ScanAgent:
        return ScanAgent(self.workflow(writer), batch_size=batch_size)

    def test_scan_drafts_the_chosen_lots_and_queues_them(self):
        agent = self.agent(TemplateWriter())
        agent.start()
        agent.wait(30)
        job = agent.snapshot()
        self.assertEqual(job["status"], DONE)
        self.assertEqual([step["state"] for step in job["steps"]], ["done"] * 3)
        self.assertEqual(len(job["items"]), 4)
        for item in job["items"]:
            self.assertEqual((item["state"], item["result"]), ("ready", "passed"))
            self.assertIn(item["draft_id"], agent.workflow.drafts)

    def test_a_second_scan_takes_the_next_lots(self):
        agent = self.agent(TemplateWriter())
        agent.start()
        agent.wait(30)
        first = {item["lot_id"] for item in agent.snapshot()["items"]}
        agent.start()
        agent.wait(30)
        second = {item["lot_id"] for item in agent.snapshot()["items"]}
        self.assertEqual(len(second), 4)
        self.assertFalse(first & second)

    def test_approved_drafts_show_in_the_queue(self):
        agent = self.agent(TemplateWriter())
        agent.start()
        agent.wait(30)
        draft_id = agent.snapshot()["items"][0]["draft_id"]
        agent.workflow.approve(draft_id)
        self.assertEqual(agent.snapshot()["items"][0]["result"], "approved")

    def test_writer_errors_are_reported_per_lot(self):
        agent = self.agent(FailingWriter())
        agent.start()
        agent.wait(30)
        job = agent.snapshot()
        self.assertEqual(job["status"], DONE)
        self.assertEqual(job["steps"][2]["state"], "failed")
        self.assertTrue(all(i["state"] == "error" for i in job["items"]))
        self.assertIn("API key", job["items"][0]["error"])
        self.assertEqual(agent.workflow.drafts, {})

    def test_a_crash_ends_the_scan_instead_of_hanging(self):
        agent = self.agent(TemplateWriter())

        def broken():
            raise RuntimeError("không đọc được kho")

        agent.workflow.catalog.eligible_lots = broken
        agent.start()
        agent.wait(30)
        job = agent.snapshot()
        self.assertEqual(job["status"], FAILED)
        self.assertIn("không đọc được kho", job["error"])

    def test_starting_while_running_returns_the_same_scan(self):
        writer = BlockedWriter()
        agent = self.agent(writer, batch_size=2)
        first = agent.start()
        self.assertEqual(agent.start()["job_id"], first["job_id"])
        writer.release.set()
        agent.wait(30)
        self.assertEqual(agent.snapshot()["status"], DONE)

    def test_unknown_store_format_is_refused(self):
        with self.assertRaises(ValueError):
            self.agent(TemplateWriter()).start(format_id="khong_co")


class ScanServerTests(PostWorkflowTestCase):
    def setUp(self) -> None:
        super().setUp()
        self.agent = ScanAgent(self.workflow(TemplateWriter()), batch_size=3)
        handler = make_handler(self.agent.workflow, self.agent)
        handler.log_message = lambda *args: None
        server = ThreadingHTTPServer(("127.0.0.1", 0), handler)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        self.base = f"http://127.0.0.1:{server.server_port}"

    def get(self, path):
        with urlopen(self.base + path) as response:
            return json.load(response)

    def post(self, path, body):
        request = Request(
            self.base + path,
            data=json.dumps(body).encode("utf-8"),
            headers={"Content-Type": "application/json"},
        )
        with urlopen(request) as response:
            return json.load(response)

    def test_no_scan_yet(self):
        self.assertIsNone(self.get("/api/scan")["job"])

    def test_scan_then_open_a_queued_draft(self):
        self.assertEqual(self.post("/api/scan", {})["job"]["status"], "RUNNING")
        self.agent.wait(30)
        job = self.get("/api/scan")["job"]
        self.assertEqual(len(job["items"]), 3)
        draft = self.get("/api/drafts/" + job["items"][0]["draft_id"])
        self.assertEqual(draft["facts"]["lot_id"], job["items"][0]["lot_id"])

    def test_unknown_draft_and_bad_format(self):
        with self.assertRaises(HTTPError) as caught:
            self.get("/api/drafts/abc123")
        self.assertEqual(caught.exception.code, 404)
        with self.assertRaises(HTTPError) as caught:
            self.post("/api/scan", {"format": "khong_co"})
        self.assertEqual(caught.exception.code, 400)

    def test_lots_tell_which_date_the_data_is_counted_from(self):
        data = self.get("/api/lots")
        self.assertEqual(data["as_of"], self.catalog.as_of())
        self.assertRegex(data["today"], r"^\d{4}-\d{2}-\d{2}$")


if __name__ == "__main__":
    unittest.main()
