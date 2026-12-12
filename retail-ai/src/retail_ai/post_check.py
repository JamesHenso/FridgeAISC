"""Step 5: rule-based checks on a post template before a human sees it as ready."""

from __future__ import annotations

import re
import unicodedata
from dataclasses import dataclass
from typing import Sequence

from .post_facts import PostFacts


PLACEHOLDER = re.compile(r"\{([a-z_]+)\}")
# Each group is satisfied by any one of its placeholders.
REQUIRED_PLACEHOLDERS = (("ten", "ten_in_hoa"), ("gia_giam",), ("hsd",), ("dia_chi",))
# Prices or percentages spelled out in words would slip past the digit check.
SPELLED_NUMBERS = re.compile(
    r"(?<!\w)(nghìn|ngàn|triệu|phần trăm|nửa giá|đồng giá)(?!\w)|%"
)


@dataclass(frozen=True)
class CheckResult:
    name: str
    passed: bool | None  # None means the check did not run
    problems: tuple[str, ...] = ()


def _normalize(text: str) -> str:
    return unicodedata.normalize("NFC", text).lower()


def check_facts(template: str, facts: PostFacts) -> CheckResult:
    """The writer may only express numbers through placeholders."""
    problems: list[str] = []
    known = facts.placeholders()
    used = set(PLACEHOLDER.findall(template))
    for name in sorted(used - known.keys()):
        problems.append(f"Dùng ô dữ liệu không tồn tại: {{{name}}}")
    for group in REQUIRED_PLACEHOLDERS:
        if not used.intersection(group):
            problems.append(f"Thiếu thông tin bắt buộc {{{group[0]}}}")
    prose = PLACEHOLDER.sub(" ", template)
    # Something like {Gia_giam} or {{hsd}} would reach customers with its braces.
    if "{" in prose or "}" in prose:
        problems.append("Có ô dữ liệu viết sai, còn sót dấu ngoặc nhọn")
    typed = re.findall(r"\S*\d\S*", prose)
    if typed:
        problems.append(f"Tự gõ số thay vì dùng dữ liệu kho: {', '.join(typed[:5])}")
    spelled = sorted({m.group(0) for m in SPELLED_NUMBERS.finditer(_normalize(prose))})
    if spelled:
        problems.append(f"Tự viết giá hoặc phần trăm: {', '.join(spelled)}")
    return CheckResult("Số liệu khớp kho", not problems, tuple(problems))


def check_banned(
    template: str, banned_phrases: Sequence[str], chain_names: Sequence[str] = ()
) -> CheckResult:
    text = _normalize(PLACEHOLDER.sub(" ", template))
    hits = [
        phrase for phrase in banned_phrases
        if re.search(rf"(?<!\w){re.escape(_normalize(phrase))}(?!\w)", text)
    ]
    problems = [f"Có cụm từ không được dùng: “{phrase}”" for phrase in hits]
    for name in chain_names:
        # No word boundaries, so hashtags like #SiêuThịWinMart count too.
        pattern = r"[\s\-]*".join(map(re.escape, _normalize(name).split()))
        if re.search(pattern, text):
            problems.append(f"Ghi tên chuỗi khác: “{name}”")
    return CheckResult("Không có từ cấm", not problems, tuple(problems))


def render(template: str, facts: PostFacts) -> str:
    values = facts.placeholders()
    return PLACEHOLDER.sub(lambda m: values.get(m.group(1), m.group(0)), template)
