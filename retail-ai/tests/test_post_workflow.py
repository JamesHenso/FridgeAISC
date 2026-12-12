import json
import shutil
import sys
import tempfile
import threading
import unittest
from http.server import ThreadingHTTPServer
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.post_check import check_banned, check_facts, render
from retail_ai.post_facts import LotCatalog
from retail_ai.post_server import make_handler
from retail_ai.post_workflow import APPROVED, PostWorkflow
from retail_ai.post_writer import (
    DEFAULT_TEMPLATE,
    FUN_TEMPLATE,
    SHORT_TEMPLATE,
    LlmWriter,
    TemplateWriter,
    WriterError,
    WriterOutput,
)


class ScriptedWriter:
    """Returns queued templates, recording what it was asked."""

    label = "scripted"

    def __init__(self, *templates: str, claims: list[str] | None = None) -> None:
        self.templates = list(templates)
        self.claims = claims
        self.requests = []

    def write(self, request):
        self.requests.append(request)
        template = self.templates.pop(0) if len(self.templates) > 1 else self.templates[0]
        return WriterOutput(template)

    def review(self, facts, template):
        return self.claims


class PostWorkflowTestCase(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.data = self.root / "data"
        shutil.copytree(PROJECT_ROOT / "data" / "generated", self.data)
        self.catalog = LotCatalog(self.data, PROJECT_ROOT / "config")
        self.lot = self.catalog.eligible_lots()[0]

    def workflow(self, writer) -> PostWorkflow:
        return PostWorkflow(self.catalog, writer, self.root / "posts")

    def sell_out(self, lot_id: str) -> None:
        path = self.data / "inventory_lots.csv"
        lines = path.read_text(encoding="utf-8").splitlines()
        for index, line in enumerate(lines):
            cells = line.split(",")
            if cells[0] == lot_id:
                cells[3], cells[7] = "0", "DEPLETED"
                lines[index] = ",".join(cells)
        path.write_text("\n".join(lines) + "\n", encoding="utf-8")


class LotSelectionTests(PostWorkflowTestCase):
    def test_only_lots_with_one_to_three_days_left_most_urgent_first(self):
        lots = self.catalog.eligible_lots()
        self.assertTrue(lots)
        self.assertTrue(all(1 <= lot.days_left <= 3 and lot.quantity > 0 for lot in lots))
        self.assertEqual([lot.days_left for lot in lots], sorted(l.days_left for l in lots))

    def test_discount_respects_cap_for_days_left(self):
        caps = self.catalog.config["max_discount_by_days"]
        for lot in self.catalog.eligible_lots():
            self.assertLessEqual(lot.discount_percent, caps[str(lot.days_left)])
            self.assertLess(lot.sale_price, lot.original_price)


class CheckTests(PostWorkflowTestCase):
    def test_built_in_templates_pass_every_rule(self):
        banned = self.catalog.config["banned_phrases"]
        for template in (DEFAULT_TEMPLATE, SHORT_TEMPLATE, FUN_TEMPLATE):
            self.assertEqual(check_facts(template, self.lot).problems, ())
            self.assertEqual(check_banned(template, banned).problems, ())
            self.assertNotIn("{", render(template, self.lot))

    def test_typed_numbers_and_spelled_discounts_fail(self):
        for extra in (" Giảm 50% luôn", " chỉ 9000đ", " rẻ hơn nửa giá", " giảm năm mươi phần trăm"):
            self.assertFalse(check_facts(DEFAULT_TEMPLATE + extra, self.lot).passed, extra)

    def test_missing_expiry_and_unknown_placeholder_fail(self):
        self.assertFalse(check_facts(DEFAULT_TEMPLATE.replace("{hsd}", ""), self.lot).passed)
        self.assertFalse(check_facts(DEFAULT_TEMPLATE + " {qua_tang}", self.lot).passed)

    def test_misspelled_placeholders_fail(self):
        for extra in (" {{gia_goc}}", " {Gia_goc}", " { giam }", " {giá}"):
            self.assertFalse(check_facts(DEFAULT_TEMPLATE + extra, self.lot).passed, extra)

    def test_banned_phrases_match_whole_words(self):
        banned = self.catalog.config["banned_phrases"]
        self.assertFalse(check_banned("Sữa TỐT NHẤT khu phố", banned).passed)
        self.assertTrue(check_banned("Tốt nhấtt", banned).passed)


class WorkflowTests(PostWorkflowTestCase):
    def test_failed_draft_is_rewritten_with_the_problems(self):
        writer = ScriptedWriter(DEFAULT_TEMPLATE + " giảm 50%", DEFAULT_TEMPLATE)
        draft = self.workflow(writer).create(self.lot.lot_id)
        self.assertTrue(draft.current.passed)
        self.assertEqual(draft.current.attempts, 2)
        self.assertTrue(writer.requests[1].problems)

    def test_gives_up_after_the_limit_and_cannot_be_approved(self):
        writer = ScriptedWriter(DEFAULT_TEMPLATE + " giảm 50%")
        workflow = self.workflow(writer)
        draft = workflow.create(self.lot.lot_id)
        self.assertEqual(draft.current.attempts, 3)
        self.assertFalse(draft.current.passed)
        with self.assertRaises(ValueError):
            workflow.approve(draft.draft_id)

    def test_unsupported_claim_found_by_reviewer_blocks_approval(self):
        writer = ScriptedWriter(DEFAULT_TEMPLATE, claims=["tốt cho người tiểu đường"])
        workflow = self.workflow(writer)
        draft = workflow.create(self.lot.lot_id)
        self.assertFalse(draft.current.passed)

    def test_chat_edit_adds_a_version_built_on_the_one_being_viewed(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create(self.lot.lot_id)
        workflow.revise(draft.draft_id, "ngắn lại")
        self.assertEqual(draft.current.template, SHORT_TEMPLATE)
        workflow.revise(draft.draft_id, "vui hơn", 1)
        self.assertEqual(draft.current.template, FUN_TEMPLATE)
        self.assertEqual(draft.current.requests, ("vui hơn",))
        self.assertEqual(len(draft.versions), 3)

    def test_edit_that_changes_nothing_adds_no_version_and_says_why(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create(self.lot.lot_id)
        with self.assertRaisesRegex(ValueError, "chỉ hiểu"):
            workflow.revise(draft.draft_id, "ghi giảm 50% đi")
        self.assertEqual(len(draft.versions), 1)

    def test_older_version_can_be_approved_without_creating_a_new_one(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create(self.lot.lot_id)
        workflow.revise(draft.draft_id, "ngắn lại")
        workflow.approve(draft.draft_id, 1)
        saved = (self.root / "posts" / f"{draft.draft_id}.txt").read_text(encoding="utf-8")
        self.assertEqual(saved, draft.versions[0].text + "\n")
        self.assertEqual((draft.approved_version, len(draft.versions)), (1, 2))

    def test_failed_ai_call_leaves_draft_unchanged(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create(self.lot.lot_id)

        class Broken(ScriptedWriter):
            def write(self, request):
                raise WriterError("down")

        workflow.writer = Broken(DEFAULT_TEMPLATE)
        with self.assertRaises(WriterError):
            workflow.revise(draft.draft_id, "vui hơn")
        self.assertEqual(len(draft.versions), 1)

    def test_approve_saves_text_and_locks_draft(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create(self.lot.lot_id)
        workflow.approve(draft.draft_id)
        self.assertEqual(draft.status, APPROVED)
        saved = (self.root / "posts" / f"{draft.draft_id}.txt").read_text(encoding="utf-8")
        self.assertIn(self.lot.placeholders()["gia_giam"], saved)
        with self.assertRaises(ValueError):
            workflow.revise(draft.draft_id, "ngắn lại")

    def test_cannot_approve_after_lot_sells_out(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create(self.lot.lot_id)
        self.sell_out(self.lot.lot_id)
        with self.assertRaises(ValueError):
            workflow.approve(draft.draft_id)


class StoreFormatTests(PostWorkflowTestCase):
    def test_every_store_format_passes_the_checks(self):
        workflow = self.workflow(TemplateWriter())
        self.assertEqual(
            set(workflow.formats),
            {"winmart", "gs25", "bach_hoa_xanh", "kingfoodmart", "circle_k", "seven_eleven"},
        )
        for format_id, store_format in workflow.formats.items():
            draft = workflow.create(self.lot.lot_id, format_id=format_id)
            self.assertEqual(draft.current.template, store_format.template)
            self.assertTrue(draft.current.passed, (format_id, draft.current.checks))
            self.assertNotIn("{", draft.current.text)

    def test_posts_may_not_name_a_chain(self):
        names = self.workflow(TemplateWriter()).chain_names
        banned = self.catalog.config["banned_phrases"]
        for text in (
            "Ghé Circle K nha", "#CircleKVietNam", "tại WinMart+", "#SiêuThịWinmart đây",
            "ghé nhà Bảy", "7-Eleven", "#7ElevenVN", "gs 25", "Bách Hoá Xanh", "#Kingfoodmart",
        ):
            self.assertFalse(check_banned(text, banned, names).passed, text)
        self.assertTrue(check_banned("Ghé {cua_hang} nhà mình nha", banned, names).passed)

    def test_default_keyword_returns_to_the_chosen_store_format(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create(self.lot.lot_id, format_id="circle_k")
        workflow.revise(draft.draft_id, "ngắn lại")
        workflow.revise(draft.draft_id, "về mặc định")
        self.assertEqual(draft.current.template, workflow.formats["circle_k"].template)

    def test_unknown_format_is_rejected(self):
        with self.assertRaises(ValueError):
            self.workflow(TemplateWriter()).create(self.lot.lot_id, format_id="khong_co")

    def test_model_receives_the_store_guide(self):
        seen = []

        def complete(system, user):
            seen.append(json.loads(user))
            return '{"bai_viet": "{ten} {gia_giam} {hsd} {dia_chi}", "khong_co_nguon": []}'

        workflow = self.workflow(LlmWriter(complete, "fake"))
        workflow.create(self.lot.lot_id, format_id="seven_eleven")
        guide = workflow.formats["seven_eleven"].guide
        self.assertEqual(seen[0]["giong_van_mau"]["huong_dan"], guide)
        self.assertNotIn("7-Eleven", json.dumps(seen[0], ensure_ascii=False))


class LlmWriterTests(PostWorkflowTestCase):
    def test_parses_fenced_json_and_sends_style_to_model(self):
        seen = []

        def complete(system, user):
            seen.append(json.loads(user))
            return '```json\n{"bai_viet": "xin chào {ten}", "ghi_chu": ""}\n```'

        from retail_ai.post_writer import WriterRequest

        output = LlmWriter(complete, "fake").write(
            WriterRequest(self.lot, "kiểu Gen Z")
        )
        self.assertEqual(output.template, "xin chào {ten}")
        self.assertEqual(seen[0]["phong_cach_nhan_vien_muon"], "kiểu Gen Z")

    def test_non_json_answer_is_an_error(self):
        with self.assertRaises(WriterError):
            LlmWriter(lambda s, u: "xin lỗi", "fake").review(self.lot, DEFAULT_TEMPLATE)


class ServerTests(PostWorkflowTestCase):
    def setUp(self) -> None:
        super().setUp()
        handler = make_handler(self.workflow(TemplateWriter()))
        handler.log_message = lambda *args: None
        server = ThreadingHTTPServer(("127.0.0.1", 0), handler)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        self.base = f"http://127.0.0.1:{server.server_port}"

    def post(self, path, body, content_type="application/json"):
        request = Request(
            self.base + path,
            data=json.dumps(body).encode("utf-8"),
            headers={"Content-Type": content_type},
        )
        with urlopen(request) as response:
            return json.load(response)

    def test_create_revise_approve_over_http(self):
        draft = self.post("/api/drafts", {"lot_id": self.lot.lot_id})
        path = f"/api/drafts/{draft['draft_id']}"
        self.assertEqual(len(self.post(path + "/revise", {"message": "vui hơn"})["versions"]), 2)
        self.assertEqual(self.post(path + "/approve", {})["status"], APPROVED)

    def test_rejects_non_json_posts(self):
        with self.assertRaises(HTTPError) as caught:
            self.post("/api/drafts", {"lot_id": self.lot.lot_id}, "text/plain")
        self.assertEqual(caught.exception.code, 415)


if __name__ == "__main__":
    unittest.main()
