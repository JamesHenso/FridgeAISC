import json
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from datetime import date
from io import StringIO
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.cli import main
from retail_ai.post_check import check_banned, check_facts, render
from retail_ai.post_facts import EXPIRED, EXPIRES_TODAY, NEAR_EXPIRY, OK, build_facts, scan
from retail_ai.post_workflow import APPROVED, PostWorkflow
from retail_ai.post_writer import (
    DEFAULT_TEMPLATE,
    FUN_TEMPLATE,
    SHORT_TEMPLATE,
    LlmWriter,
    TemplateWriter,
    WriterError,
    WriterOutput,
    WriterRequest,
)
from retail_ai.store import SeedStore

TODAY = date(2026, 12, 12)
CONFIG = json.loads((PROJECT_ROOT / "config" / "post_writer.json").read_text(encoding="utf-8"))
FORMATS = PROJECT_ROOT / "config" / "store_formats.json"

STORES = "ma_cn,ten_cn,dia_chi\n1531,WM HNI Thăng Long,\"Làng Quốc tế, Cầu Giấy, Hà Nội\"\n"
PRODUCTS = (
    "ma_sp,ten,danh_muc,don_vi,thoi_han_sd,gia_niem_yet,anh\n"
    "S1,Sữa tươi TH True Milk hộp 1L,Sữa tươi,hộp 1L,180,44500,S1.webp\n"
    "S2,Cá nục gai tươi,Hải sản,kg,2,109900,S2.webp\n"
)
LOTS = (
    "ma_lo,ma_sp,ma_cn,so_luong,han_dung,gia_goc\n"
    "L0001,S1,1531,18,2026-12-14,44500\n"   # near expiry
    "L0002,S2,1531,5,2026-12-12,109900\n"   # expires today
    "L0003,S1,1531,9,2026-12-10,44500\n"    # expired
    "L0004,S1,1531,20,2027-03-01,44500\n"   # fine
    "L0005,S2,1531,0,2026-12-13,109900\n"   # sold out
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


class FlowTestCase(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.data = Path(temporary.name)
        seed = self.data / "seed"
        seed.mkdir()
        (seed / "stores.csv").write_text(STORES, encoding="utf-8")
        (seed / "products.csv").write_text(PRODUCTS, encoding="utf-8")
        (seed / "lots.csv").write_text(LOTS, encoding="utf-8")
        self.store = SeedStore(self.data)
        view = next(v for v in scan(self.store, TODAY, 3) if v.lot.ma_lo == "L0001")
        self.facts = build_facts(view, 33000)

    def workflow(self, writer) -> PostWorkflow:
        return PostWorkflow(self.store, writer, CONFIG, FORMATS, TODAY)

    def set_quantity(self, ma_lo: str, quantity: int) -> None:
        path = self.data / "seed" / "lots.csv"
        lines = path.read_text(encoding="utf-8").splitlines()
        lines = [
            ",".join([c[0], c[1], c[2], str(quantity), *c[4:]]) if (c := line.split(","))[0] == ma_lo
            else line for line in lines
        ]
        path.write_text("\n".join(lines) + "\n", encoding="utf-8")


class ScanTests(FlowTestCase):
    def test_status_of_every_lot_and_most_urgent_first(self):
        views = scan(self.store, TODAY, 3)
        status = {v.lot.ma_lo: v.status for v in views}
        self.assertEqual(status, {
            "L0001": NEAR_EXPIRY, "L0002": EXPIRES_TODAY, "L0003": EXPIRED,
            "L0004": OK, "L0005": NEAR_EXPIRY,
        })
        self.assertEqual([v.days_left for v in views], sorted(v.days_left for v in views))

    def test_only_sellable_near_expiry_lots_need_posts(self):
        workflow = self.workflow(TemplateWriter())
        self.assertEqual([v.lot.ma_lo for v in workflow.lots_needing_posts()], ["L0002", "L0001"])
        workflow.create("L0001", 33000)
        self.assertEqual([v.lot.ma_lo for v in workflow.lots_needing_posts()], ["L0002"])

    def test_new_price_must_be_below_original(self):
        workflow = self.workflow(TemplateWriter())
        for price in (0, -1, 44500, 50000):
            with self.assertRaises(ValueError):
                workflow.create("L0001", price)

    def test_expired_fine_or_sold_out_lots_cannot_get_a_post(self):
        workflow = self.workflow(TemplateWriter())
        for ma_lo in ("L0003", "L0004", "L0005"):
            with self.assertRaises(ValueError):
                workflow.create(ma_lo, 1000)
        with self.assertRaises(ValueError):
            workflow.create("L9999", 1000)


class LotEntryTests(FlowTestCase):
    def test_add_lot_uses_listed_price_by_default_and_next_number(self):
        lot = self.store.add_lot("S2", "1531", 4, date(2026, 12, 13))
        self.assertEqual((lot.ma_lo, lot.gia_goc), ("L0006", 109900))
        self.assertEqual(self.store.lot("L0006"), lot)
        other = self.store.add_lot("S1", "1531", 2, date(2026, 12, 20), 40000)
        self.assertEqual((other.ma_lo, other.gia_goc), ("L0007", 40000))

    def test_add_lot_rejects_unknown_codes_and_bad_numbers(self):
        for args in (("X", "1531", 1), ("S1", "9999", 1), ("S1", "1531", 0)):
            with self.assertRaises(ValueError):
                self.store.add_lot(*args, date(2026, 12, 13))
        with self.assertRaises(ValueError):
            self.store.add_lot("S1", "1531", 1, date(2026, 12, 13), 0)


class CheckTests(FlowTestCase):
    def test_placeholders_are_the_agreed_eight(self):
        values = self.facts.placeholders()
        self.assertEqual(set(values), {"ten", "gia_goc", "gia_moi", "giam", "hsd", "so_luong", "cua_hang", "dia_chi"})
        self.assertEqual(values["gia_moi"], "33.000đ")
        self.assertEqual(values["giam"], "26%")
        self.assertEqual(values["hsd"], "14/12/2026")
        self.assertEqual(values["so_luong"], "18 hộp 1L")

    def test_built_in_templates_pass_every_rule(self):
        for template in (DEFAULT_TEMPLATE, SHORT_TEMPLATE, FUN_TEMPLATE):
            self.assertEqual(check_facts(template, self.facts).problems, ())
            self.assertEqual(check_banned(template, CONFIG["banned_phrases"]).problems, ())
            self.assertNotIn("{", render(template, self.facts))

    def test_typed_numbers_and_spelled_discounts_fail(self):
        for extra in (" Giảm 50% luôn", " chỉ 9000đ", " rẻ hơn nửa giá", " giảm năm mươi phần trăm"):
            self.assertFalse(check_facts(DEFAULT_TEMPLATE + extra, self.facts).passed, extra)

    def test_missing_required_or_unknown_placeholder_fails(self):
        for name in ("{ten}", "{gia_moi}", "{hsd}", "{dia_chi}"):
            self.assertFalse(check_facts(DEFAULT_TEMPLATE.replace(name, ""), self.facts).passed, name)
        for old in (" {gia_giam}", " {ten_in_hoa}", " {qua_tang}"):
            self.assertFalse(check_facts(DEFAULT_TEMPLATE + old, self.facts).passed, old)

    def test_misspelled_placeholders_fail(self):
        for extra in (" {{gia_goc}}", " {Gia_goc}", " { giam }", " {giá}"):
            self.assertFalse(check_facts(DEFAULT_TEMPLATE + extra, self.facts).passed, extra)

    def test_banned_phrases_match_whole_words(self):
        self.assertFalse(check_banned("Sữa TỐT NHẤT khu phố", CONFIG["banned_phrases"]).passed)
        self.assertTrue(check_banned("Tốt nhấtt", CONFIG["banned_phrases"]).passed)


class WorkflowTests(FlowTestCase):
    def test_failed_draft_is_rewritten_with_the_problems(self):
        writer = ScriptedWriter(DEFAULT_TEMPLATE + " giảm 50%", DEFAULT_TEMPLATE)
        draft = self.workflow(writer).create("L0001", 33000)
        self.assertTrue(draft.current.passed)
        self.assertEqual(draft.current.attempts, 2)
        self.assertTrue(writer.requests[1].problems)

    def test_gives_up_after_the_limit_and_cannot_be_approved(self):
        workflow = self.workflow(ScriptedWriter(DEFAULT_TEMPLATE + " giảm 50%"))
        draft = workflow.create("L0001", 33000)
        self.assertEqual(draft.current.attempts, 1 + CONFIG["max_rewrites"])
        self.assertFalse(draft.current.passed)
        with self.assertRaises(ValueError):
            workflow.approve(draft.post_id)

    def test_unsupported_claim_found_by_reviewer_blocks_approval(self):
        writer = ScriptedWriter(DEFAULT_TEMPLATE, claims=["tốt cho người tiểu đường"])
        self.assertFalse(self.workflow(writer).create("L0001", 33000).current.passed)

    def test_post_is_saved_and_survives_a_new_workflow(self):
        draft = self.workflow(TemplateWriter()).create("L0001", 33000)
        again = self.workflow(TemplateWriter()).post(draft.post_id)
        self.assertEqual(again.to_dict(), draft.to_dict())
        self.assertIn("33.000đ", again.current.text)

    def test_one_pending_post_per_lot(self):
        workflow = self.workflow(TemplateWriter())
        workflow.create("L0001", 33000)
        with self.assertRaises(ValueError):
            workflow.create("L0001", 30000)

    def test_edit_adds_a_version_built_on_the_one_being_viewed(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create("L0001", 33000)
        draft = workflow.revise(draft.post_id, "ngắn lại")
        self.assertEqual(draft.current.template, SHORT_TEMPLATE)
        draft = workflow.revise(draft.post_id, "vui hơn", 1)
        self.assertEqual(draft.current.template, FUN_TEMPLATE)
        self.assertEqual(draft.current.requests, ("vui hơn",))
        self.assertEqual(len(draft.versions), 3)

    def test_edit_that_changes_nothing_adds_no_version_and_says_why(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create("L0001", 33000)
        with self.assertRaisesRegex(ValueError, "chỉ hiểu"):
            workflow.revise(draft.post_id, "ghi giảm 50% đi")
        self.assertEqual(len(workflow.post(draft.post_id).versions), 1)

    def test_failed_ai_call_leaves_post_unchanged(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create("L0001", 33000)

        class Broken(ScriptedWriter):
            def write(self, request):
                raise WriterError("down")

        workflow.writer = Broken(DEFAULT_TEMPLATE)
        with self.assertRaises(WriterError):
            workflow.revise(draft.post_id, "vui hơn")
        self.assertEqual(len(workflow.post(draft.post_id).versions), 1)

    def test_approve_older_version_records_who_and_locks(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create("L0001", 33000)
        workflow.revise(draft.post_id, "ngắn lại")
        draft = workflow.approve(draft.post_id, 1, "Quản lý An")
        self.assertEqual((draft.status, draft.approved_version, draft.approved_by), (APPROVED, 1, "Quản lý An"))
        self.assertTrue(draft.approved_at)
        with self.assertRaises(ValueError):
            workflow.revise(draft.post_id, "ngắn lại")

    def test_cannot_approve_after_stock_changes_or_sells_out(self):
        workflow = self.workflow(TemplateWriter())
        draft = workflow.create("L0001", 33000)
        self.set_quantity("L0001", 7)
        with self.assertRaisesRegex(ValueError, "thay đổi"):
            workflow.approve(draft.post_id)
        self.set_quantity("L0001", 0)
        with self.assertRaises(ValueError):
            workflow.approve(draft.post_id)


class StoreFormatTests(FlowTestCase):
    def test_every_store_format_passes_the_checks(self):
        workflow = self.workflow(TemplateWriter())
        for index, (format_id, store_format) in enumerate(workflow.formats.items()):
            lot = self.store.add_lot("S1", "1531", 3, date(2026, 12, 13)).ma_lo
            draft = workflow.create(lot, 30000 + index, format_id=format_id)
            self.assertEqual(draft.current.template, store_format.template)
            self.assertTrue(draft.current.passed, (format_id, draft.current.checks))
            self.assertNotIn("{", draft.current.text)

    def test_posts_may_not_name_a_chain(self):
        names = self.workflow(TemplateWriter()).chain_names
        banned = CONFIG["banned_phrases"]
        for text in ("Ghé Circle K nha", "#CircleKVietNam", "ghé nhà Bảy", "7-Eleven", "gs 25", "Bách Hoá Xanh"):
            self.assertFalse(check_banned(text, banned, names).passed, text)
        self.assertTrue(check_banned("Ghé {cua_hang} nhà mình nha", banned, names).passed)

    def test_unknown_format_is_rejected(self):
        with self.assertRaises(ValueError):
            self.workflow(TemplateWriter()).create("L0001", 33000, format_id="khong_co")

    def test_model_receives_the_store_guide_and_eight_values(self):
        seen = []

        def complete(system, user):
            seen.append(json.loads(user))
            return '{"bai_viet": "{ten} {gia_moi} {hsd} {dia_chi}", "khong_co_nguon": []}'

        workflow = self.workflow(LlmWriter(complete, "fake"))
        workflow.create("L0001", 33000, format_id="seven_eleven")
        self.assertEqual(seen[0]["giong_van_mau"]["huong_dan"], workflow.formats["seven_eleven"].guide)
        self.assertEqual(len(seen[0]["du_lieu"]["gia_tri_cac_o"]), 8)


class LlmWriterTests(FlowTestCase):
    def test_parses_fenced_json_and_sends_style_to_model(self):
        seen = []

        def complete(system, user):
            seen.append(json.loads(user))
            return '```json\n{"bai_viet": "xin chào {ten}", "ghi_chu": ""}\n```'

        output = LlmWriter(complete, "fake").write(WriterRequest(self.facts, "kiểu Gen Z"))
        self.assertEqual(output.template, "xin chào {ten}")
        self.assertEqual(seen[0]["phong_cach_nhan_vien_muon"], "kiểu Gen Z")

    def test_non_json_answer_is_an_error(self):
        with self.assertRaises(WriterError):
            LlmWriter(lambda s, u: "xin lỗi", "fake").review(self.facts, DEFAULT_TEMPLATE)


class CliTests(FlowTestCase):
    def run_cli(self, *args: str) -> str:
        out = StringIO()
        with redirect_stdout(out):
            main([*args, "--data", str(self.data), "--as-of", TODAY.isoformat()], writer=TemplateWriter())
        return out.getvalue()

    def test_scan_add_create_approve(self):
        self.assertIn("2 lô cận hạn chưa có bài", self.run_cli("scan"))
        self.assertIn("L0006", self.run_cli("add-lot", "--product", "S2", "--store", "1531",
                                            "--quantity", "3", "--expiry", "2026-12-13"))
        created = self.run_cli("create-post", "--lot", "L0006", "--new-price", "80000")
        self.assertIn("80.000đ", created)
        post_id = created.split()[1]
        self.assertIn("Đã duyệt", self.run_cli("approve-post", "--post", post_id, "--by", "An"))
        self.assertIn(APPROVED, self.run_cli("list-posts"))


if __name__ == "__main__":
    unittest.main()
