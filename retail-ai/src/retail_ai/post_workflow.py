"""The supermarket flow after the scan.

pick a near-expiry lot -> staff type the new price -> pick a template -> the
system fills the 8 values and checks the text -> (optional) AI adjusts the
format on request -> a person approves. Nothing is published.

Posts are saved through the data layer after every change.
"""

from __future__ import annotations

import uuid
from dataclasses import asdict, dataclass, field
from datetime import date, datetime
from pathlib import Path

from .post_check import CheckResult, check_banned, check_facts, render
from .post_facts import LotView, PostFacts, build_facts, scan
from .post_formats import StoreFormat, load_store_formats
from .post_writer import PostWriter, WriterRequest
from .store import SeedStore

PENDING = "PENDING_APPROVAL"
APPROVED = "APPROVED"
REVIEW_NAME = "Không bịa thông tin (AI soát)"


@dataclass(frozen=True)
class Version:
    number: int
    template: str
    text: str
    checks: tuple[CheckResult, ...]
    note: str
    requests: tuple[str, ...]  # every edit asked for to reach this version
    attempts: int

    @property
    def passed(self) -> bool:
        return all(check.passed is not False for check in self.checks)

    @classmethod
    def from_dict(cls, data: dict) -> "Version":
        return cls(
            data["number"], data["template"], data["text"],
            tuple(CheckResult(c["name"], c["passed"], tuple(c["problems"])) for c in data["checks"]),
            data["note"], tuple(data["requests"]), data["attempts"],
        )


@dataclass
class Draft:
    post_id: str
    facts: PostFacts
    format_id: str
    style: str
    created_at: str
    versions: list[Version] = field(default_factory=list)
    status: str = PENDING
    approved_version: int | None = None
    approved_by: str = ""
    approved_at: str = ""

    @property
    def current(self) -> Version:
        return self.versions[-1]

    def version(self, number: int | None = None) -> Version:
        """A version by number; the newest one when no number is given."""
        if number is None:
            return self.current
        found = next((v for v in self.versions if v.number == number), None)
        if found is None:
            raise ValueError("Không có phiên bản này")
        return found

    def to_dict(self) -> dict:
        data = asdict(self)
        data["versions"] = [{**asdict(v), "passed": v.passed} for v in self.versions]
        return data

    @classmethod
    def from_dict(cls, data: dict) -> "Draft":
        return cls(
            post_id=data["post_id"],
            facts=PostFacts(**data["facts"]),
            format_id=data["format_id"],
            style=data["style"],
            created_at=data["created_at"],
            versions=[Version.from_dict(v) for v in data["versions"]],
            status=data["status"],
            approved_version=data["approved_version"],
            approved_by=data["approved_by"],
            approved_at=data["approved_at"],
        )


class PostWorkflow:
    def __init__(
        self,
        store: SeedStore,
        writer: PostWriter,
        config: dict,
        formats_path: str | Path,
        today: date | None = None,
    ) -> None:
        self.store = store
        self.writer = writer
        self.config = config
        self.today = today or date.today()
        self.formats: dict[str, StoreFormat] = load_store_formats(formats_path)
        self.chain_names = tuple(
            name for item in self.formats.values() for name in item.chain_names
        )

    # --- reading -----------------------------------------------------------

    def scan(self, ma_cn: str | None = None) -> list[LotView]:
        return scan(self.store, self.today, self.config["near_expiry_days"], ma_cn)

    def posts(self) -> list[Draft]:
        return [Draft.from_dict(row) for row in self.store.load_posts()]

    def post(self, post_id: str) -> Draft:
        found = next((d for d in self.posts() if d.post_id == post_id), None)
        if found is None:
            raise ValueError("Không tìm thấy bài")
        return found

    def lots_needing_posts(self, ma_cn: str | None = None) -> list[LotView]:
        """Near-expiry lots in stock that have no post yet: staff should price these."""
        taken = {d.facts.ma_lo for d in self.posts()}
        return [v for v in self.scan(ma_cn) if v.postable and v.lot.ma_lo not in taken]

    # --- changing ----------------------------------------------------------

    def create(self, ma_lo: str, gia_moi: int, format_id: str = "", style: str = "") -> Draft:
        if format_id and format_id not in self.formats:
            raise ValueError("Không có mẫu bài này")
        view = self._view(ma_lo)
        if any(d.facts.ma_lo == ma_lo and d.status == PENDING for d in self.posts()):
            raise ValueError("Lô này đã có bài đang chờ duyệt")
        draft = Draft(
            post_id=uuid.uuid4().hex[:12],
            facts=build_facts(view, gia_moi),
            format_id=format_id,
            style=style.strip(),
            created_at=_now(),
        )
        draft.versions.append(self._produce(draft, previous=None, requests=()))
        self._save(draft)
        return draft

    def revise(self, post_id: str, message: str, number: int | None = None) -> Draft:
        """Add a new version by editing version ``number`` (AI adjusts the format)."""
        draft = self._editable(post_id)
        message = message.strip()
        if not message:
            raise ValueError("Hãy nhập nội dung cần sửa")
        base = draft.version(number)
        version = self._produce(draft, previous=base.template, requests=(*base.requests, message))
        if version.template == base.template:
            raise ValueError(f"Bài chưa thay đổi. {version.note}".strip())
        draft.versions.append(version)
        self._save(draft)
        return draft

    def approve(self, post_id: str, number: int | None = None, approved_by: str = "") -> Draft:
        draft = self._editable(post_id)
        chosen = draft.version(number)
        if not chosen.passed:
            raise ValueError("Bài chưa qua kiểm tra, hãy sửa trước khi duyệt")
        # Stock may have sold out, expired or been corrected since the draft was written.
        latest = build_facts(self._view(draft.facts.ma_lo), draft.facts.gia_moi)
        if latest != draft.facts:
            raise ValueError("Số liệu của lô đã thay đổi, hãy tạo bài mới")
        draft.status = APPROVED
        draft.approved_version = chosen.number
        draft.approved_by = approved_by.strip()
        draft.approved_at = _now()
        self._save(draft)
        return draft

    # --- helpers -----------------------------------------------------------

    def _view(self, ma_lo: str) -> LotView:
        view = next((v for v in self.scan() if v.lot.ma_lo == ma_lo), None)
        if view is None:
            raise ValueError(f"Không có lô {ma_lo}")
        return view

    def _editable(self, post_id: str) -> Draft:
        draft = self.post(post_id)
        if draft.status != PENDING:
            raise ValueError("Bài đã duyệt, không sửa được nữa")
        return draft

    def _save(self, draft: Draft) -> None:
        rows = [row for row in self.store.load_posts() if row["post_id"] != draft.post_id]
        self.store.save_posts([*rows, draft.to_dict()])

    def _produce(self, draft: Draft, *, previous: str | None, requests: tuple[str, ...]) -> Version:
        """Write, check, and let the writer fix its own failures a few times."""
        problems: tuple[str, ...] = ()
        store_format = self.formats.get(draft.format_id)
        for attempt in range(1, 2 + self.config["max_rewrites"]):
            output = self.writer.write(WriterRequest(
                facts=draft.facts,
                style=draft.style,
                previous=previous,
                edit_requests=requests,
                problems=problems,
                store_format=store_format,
            ))
            checks = self._check(output.template, draft.facts)
            problems = tuple(p for c in checks if c.passed is False for p in c.problems)
            if not problems:
                break
            previous = output.template
        return Version(
            number=len(draft.versions) + 1,
            template=output.template,
            text=render(output.template, draft.facts),
            checks=checks,
            note=output.note,
            requests=requests,
            attempts=attempt,
        )

    def _check(self, template: str, facts: PostFacts) -> tuple[CheckResult, ...]:
        rules = (
            check_facts(template, facts),
            check_banned(template, self.config["banned_phrases"], self.chain_names),
        )
        # Do not pay for an AI review of a draft that already fails the rules.
        if not all(check.passed for check in rules):
            return (*rules, CheckResult(REVIEW_NAME, None))
        claims = self.writer.review(facts, template)
        if claims is None:
            return (*rules, CheckResult(REVIEW_NAME, None))
        problems = tuple(f"Không có nguồn: “{claim}”" for claim in claims)
        return (*rules, CheckResult(REVIEW_NAME, not claims, problems))


def _now() -> str:
    return datetime.now().isoformat(timespec="seconds")


__all__ = ["APPROVED", "Draft", "PENDING", "PostWorkflow", "Version"]
