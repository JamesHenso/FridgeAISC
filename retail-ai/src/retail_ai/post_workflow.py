"""The whole flow: write -> check -> staff edits by chat -> approve.

Drafts live in memory; approved posts are written to disk. Nothing is published.
"""

from __future__ import annotations

import uuid
from dataclasses import asdict, dataclass, field
from pathlib import Path

from .post_check import CheckResult, check_banned, check_facts, render
from .post_facts import LotCatalog, PostFacts
from .post_formats import StoreFormat, load_store_formats
from .post_writer import PostWriter, WriterRequest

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
    requests: tuple[str, ...]  # every edit the staff asked for to reach this version
    attempts: int

    @property
    def passed(self) -> bool:
        return all(check.passed is not False for check in self.checks)


@dataclass
class Draft:
    draft_id: str
    facts: PostFacts
    style: str
    store_format: StoreFormat | None = None
    versions: list[Version] = field(default_factory=list)
    status: str = PENDING
    approved_version: int | None = None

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
        return {
            "draft_id": self.draft_id,
            "status": self.status,
            "approved_version": self.approved_version,
            "style": self.style,
            "format_name": self.store_format.name if self.store_format else "Mặc định",
            "facts": asdict(self.facts),
            "versions": [{**asdict(v), "passed": v.passed} for v in self.versions],
        }


class PostWorkflow:
    def __init__(
        self, catalog: LotCatalog, writer: PostWriter, output_dir: str | Path
    ) -> None:
        self.catalog = catalog
        self.writer = writer
        self.formats = load_store_formats(catalog.config_dir / "store_formats.json")
        self.chain_names = tuple(
            name for item in self.formats.values() for name in item.chain_names
        )
        self.output_dir = Path(output_dir)
        self.drafts: dict[str, Draft] = {}

    def create(self, lot_id: str, style: str = "", format_id: str = "") -> Draft:
        if format_id and format_id not in self.formats:
            raise ValueError("Không có kiểu cửa hàng này")
        facts = self.catalog.find(lot_id)
        if facts is None:
            raise ValueError("Lô này không còn đủ điều kiện đăng bài")
        draft = Draft(
            uuid.uuid4().hex[:12], facts, style.strip(), self.formats.get(format_id)
        )
        draft.versions.append(self._produce(draft, previous=None, requests=()))
        self.drafts[draft.draft_id] = draft
        return draft

    def revise(self, draft_id: str, message: str, number: int | None = None) -> Draft:
        """Add a new version by editing version ``number``."""
        draft = self._editable(draft_id)
        message = message.strip()
        if not message:
            raise ValueError("Hãy nhập nội dung cần sửa")
        base = draft.version(number)
        version = self._produce(
            draft, previous=base.template, requests=(*base.requests, message)
        )
        if version.template == base.template:
            raise ValueError(f"Bài chưa thay đổi. {version.note}".strip())
        draft.versions.append(version)
        return draft

    def approve(self, draft_id: str, number: int | None = None) -> Draft:
        draft = self._editable(draft_id)
        chosen = draft.version(number)
        if not chosen.passed:
            raise ValueError("Bài chưa qua kiểm tra, hãy sửa trước khi duyệt")
        # Stock may have sold out or expired since the draft was written.
        latest = self.catalog.find(draft.facts.lot_id)
        if latest is None:
            raise ValueError("Lô đã hết hàng hoặc không còn hạn, không thể đăng")
        if latest.placeholders() != draft.facts.placeholders():
            raise ValueError("Số liệu trong kho đã thay đổi, hãy tạo bài mới")
        self.output_dir.mkdir(parents=True, exist_ok=True)
        (self.output_dir / f"{draft.draft_id}.txt").write_text(
            chosen.text + "\n", encoding="utf-8"
        )
        draft.status = APPROVED
        draft.approved_version = chosen.number
        return draft

    def _editable(self, draft_id: str) -> Draft:
        draft = self.drafts.get(draft_id)
        if draft is None:
            raise ValueError("Không tìm thấy bài nháp")
        if draft.status != PENDING:
            raise ValueError("Bài đã duyệt, không sửa được nữa")
        return draft

    def _produce(
        self,
        draft: Draft,
        *,
        previous: str | None,
        requests: tuple[str, ...],
    ) -> Version:
        """Write, check, and let the writer fix its own failures a few times."""
        problems: tuple[str, ...] = ()
        max_attempts = 1 + self.catalog.config["max_rewrites"]
        for attempt in range(1, max_attempts + 1):
            output = self.writer.write(WriterRequest(
                facts=draft.facts,
                style=draft.style,
                previous=previous,
                edit_requests=requests,
                problems=problems,
                store_format=draft.store_format,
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
            check_banned(
                template, self.catalog.config["banned_phrases"], self.chain_names
            ),
        )
        # Do not pay for an AI review of a draft that already fails the rules.
        if not all(check.passed for check in rules):
            return (*rules, CheckResult(REVIEW_NAME, None))
        claims = self.writer.review(facts, template)
        if claims is None:
            return (*rules, CheckResult(REVIEW_NAME, None))
        problems = tuple(f"Không có nguồn: “{claim}”" for claim in claims)
        return (*rules, CheckResult(REVIEW_NAME, not claims, problems))
