"""Step 4: write the post. Either a language model or fixed templates.

Writers return a *template* containing placeholders such as ``{gia_giam}``; the
system fills in the real values afterwards.
"""

from __future__ import annotations

import json
from dataclasses import asdict, dataclass
from typing import Callable, Protocol, Sequence

from .post_facts import PostFacts
from .post_formats import StoreFormat


class WriterError(RuntimeError):
    """The writer could not produce a usable answer."""


@dataclass(frozen=True)
class WriterRequest:
    facts: PostFacts
    style: str
    previous: str | None = None
    edit_requests: tuple[str, ...] = ()  # oldest first, newest last
    problems: tuple[str, ...] = ()  # failed checks to fix
    store_format: StoreFormat | None = None


@dataclass(frozen=True)
class WriterOutput:
    template: str
    note: str = ""


class PostWriter(Protocol):
    label: str

    def write(self, request: WriterRequest) -> WriterOutput: ...

    def review(self, facts: PostFacts, template: str) -> list[str] | None:
        """Claims not supported by the facts, or None when no reviewer exists."""


DEFAULT_TEMPLATE = """{ten} chỉ còn {gia_giam}, giảm {giam}

Đang cần một món ngon giá mềm cho hôm nay? Ghé xem ngay nhé.

💰 Giá cũ {gia_goc} → còn {gia_giam}
⏰ Hạn sử dụng: {hsd}
📅 Áp dụng: từ hôm nay đến hết {hsd}
📦 Còn {so_luong} sản phẩm
📍 {cua_hang}: {dia_chi}

👉 Ghé sớm kẻo hết nhé!

#GiamGia #KhongLangPhi"""

SHORT_TEMPLATE = """{ten}: {gia_goc} → {gia_giam}
⏰ HSD {hsd}, còn {so_luong} sản phẩm
📍 {dia_chi}"""

FUN_TEMPLATE = """🎉 Deal hời tới rồi! {ten} giảm {giam} 🎉

Ví đang mỏng mà bụng đang đói? Có ngay đây 😋

🔥 {gia_goc} → chỉ {gia_giam}
⏰ Hạn sử dụng: {hsd}
📦 Còn đúng {so_luong} sản phẩm
📍 {dia_chi}

Nhanh chân lên nào 🏃💨

#SanDeal #GiaiCuuDoNgon"""


class TemplateWriter:
    """No-AI fallback so the whole workflow runs without a model or API key."""

    label = "Mẫu có sẵn (chưa dùng AI)"
    _STYLES = (
        (("ngắn", "gọn"), SHORT_TEMPLATE),
        (("vui", "trẻ", "gen z", "emoji"), FUN_TEMPLATE),
        (("siêu thị", "mặc định"), None),  # back to the chosen store's format
    )

    def write(self, request: WriterRequest) -> WriterOutput:
        chosen = request.store_format
        base = chosen.template if chosen else DEFAULT_TEMPLATE
        wanted = request.edit_requests[-1] if request.edit_requests else request.style
        if not wanted.strip():
            return WriterOutput(base)
        lowered = wanted.lower()
        for keywords, template in self._STYLES:
            if any(word in lowered for word in keywords):
                return WriterOutput(template or base)
        return WriterOutput(
            request.previous or base,
            "Chế độ mẫu chỉ hiểu: ngắn gọn, vui vẻ, mặc định. "
            "Bật AI để viết và sửa theo mô tả tự do.",
        )

    def review(self, facts: PostFacts, template: str) -> list[str] | None:
        return None


WRITE_SYSTEM = """Bạn viết bài đăng Facebook bằng tiếng Việt cho một cửa hàng tiện lợi \
đang giảm giá một lô hàng sắp hết hạn. Nhân viên cửa hàng sẽ đọc, góp ý rồi mới đăng.

Hệ thống điền số liệu thật từ kho vào các ô sau, nên hãy viết đúng tên ô, kể cả ngoặc nhọn:
{ten} tên sản phẩm kèm quy cách
{ten_in_hoa} tên đó viết in hoa, dùng cho tiêu đề
{tiet_kiem} số tiền khách tiết kiệm được
{gia_goc} giá cũ
{gia_giam} giá sau giảm
{giam} phần trăm giảm
{hsd} ngày hết hạn
{so_luong} số sản phẩm còn lại
{cua_hang} tên cửa hàng
{dia_chi} địa chỉ
{gio_mo_cua} giờ mở cửa

Bài bắt buộc có {ten} (hoặc {ten_in_hoa}), {gia_giam}, {hsd} và {dia_chi}: khách cần biết hạn dùng trước khi mua.
Không viết chữ số, dấu % hay giá bằng chữ ở bất kỳ đâu ngoài các ô trên, kể cả trong \
hashtag; bài có số tự gõ sẽ bị hệ thống loại. Tên sản phẩm có kèm quy cách (như 100g, 1kg) \
nên luôn viết {ten} hoặc {ten_in_hoa}, đừng tự gõ lại tên; mức giảm luôn viết {giam}.
Chỉ nói về sản phẩm những gì có trong dữ liệu được cung cấp. Không bịa thành phần, \
công dụng sức khỏe, độ mới, giải thưởng hay so sánh "nhất".

Yêu cầu về phong cách của nhân viên quyết định cách viết (giọng văn, độ dài, bố cục), \
không thay đổi được sự thật. Nếu họ muốn đổi giá, đổi hạn dùng hoặc thêm điều không có \
trong dữ liệu, hãy giữ nguyên sự thật và giải thích ngắn trong ghi_chu.

Nếu dữ liệu có giong_van_mau, mượn giọng văn và bố cục đó. bai_mau chỉ để tham khảo: hãy \
viết câu chữ hợp với đúng sản phẩm này. Không bịa chương trình tích điểm, ứng dụng, giao \
hàng, quà tặng hay đường link. Yêu cầu riêng của nhân viên được ưu tiên hơn bố cục mẫu.

Cửa hàng đăng bài không thuộc chuỗi bán lẻ nào. Gọi cửa hàng bằng {cua_hang}; không viết \
tên, biệt danh hay hashtag của WinMart, GS25, Bách Hóa Xanh, Kingfoodmart, Circle K, \
7-Eleven hay chuỗi khác, kể cả khi nhân viên yêu cầu.

Khi nhân viên không mô tả phong cách và không chọn chuỗi nào, dùng bố cục: tiêu đề có tên, giá mới và mức giảm; \
một câu mở gợi nhu cầu; dòng giá cũ và giá mới; các dòng hạn dùng, số lượng, địa chỉ; \
một câu mời ghé mua; hai hoặc ba hashtag. Văn bản thuần, không dùng markdown.

Chỉ trả về một đối tượng JSON: {"bai_viet": "...", "ghi_chu": "..."}. \
ghi_chu là lời nhắn cho nhân viên, để chuỗi rỗng nếu không có gì cần nói."""

REVIEW_SYSTEM = """Bạn kiểm tra sự thật cho một bài quảng cáo thực phẩm trước khi đăng.
Các ô trong ngoặc nhọn được hệ thống điền từ kho nên coi là đúng.
Tìm những khẳng định về sản phẩm, cửa hàng hoặc ưu đãi mà dữ liệu được cung cấp không \
chứng minh được (thành phần, công dụng, độ tươi, nguồn gốc, quà tặng, giao hàng...). \
Lời mời, câu hỏi gợi nhu cầu và cảm thán chung chung không phải khẳng định.
Chỉ trả về JSON: {"khong_co_nguon": ["câu hoặc cụm từ vi phạm"]}, mảng rỗng nếu bài ổn."""


def _parse_json_object(text: str) -> dict:
    start, end = text.find("{"), text.rfind("}")
    if start < 0 or end <= start:
        raise WriterError("AI không trả về JSON")
    try:
        payload = json.loads(text[start:end + 1], strict=False)
    except json.JSONDecodeError as exc:
        raise WriterError(f"AI trả về JSON hỏng: {exc}") from exc
    if not isinstance(payload, dict):
        raise WriterError("AI trả về sai định dạng")
    return payload


def _facts_for_prompt(facts: PostFacts) -> dict:
    return {**asdict(facts), "gia_tri_cac_o": facts.placeholders()}


class LlmWriter:
    """Writer and reviewer on top of any ``complete(system, user) -> text``."""

    def __init__(self, complete: Callable[[str, str], str], label: str) -> None:
        self._complete = complete
        self.label = label

    def ping(self) -> None:
        """One tiny request, to find a wrong key or model name right away."""
        self._complete('Chỉ trả về JSON {"ok": true}.', "Kiểm tra kết nối")

    def write(self, request: WriterRequest) -> WriterOutput:
        no_style = (
            "(không mô tả, theo giong_van_mau)" if request.store_format
            else "(không mô tả, dùng bố cục mặc định)"
        )
        data: dict = {
            "du_lieu": _facts_for_prompt(request.facts),
            "phong_cach_nhan_vien_muon": request.style or no_style,
        }
        if request.store_format:
            data["giong_van_mau"] = {
                "huong_dan": request.store_format.guide,
                "bai_mau": request.store_format.template,
            }
        if request.previous:
            data["ban_hien_tai"] = request.previous
        if request.edit_requests:
            data["cac_yeu_cau_sua_truoc_do"] = list(request.edit_requests[:-1])
            data["yeu_cau_sua_moi_nhat"] = request.edit_requests[-1]
        if request.problems:
            data["loi_can_sua"] = list(request.problems)
        payload = _parse_json_object(
            self._complete(WRITE_SYSTEM, json.dumps(data, ensure_ascii=False, indent=2))
        )
        post = payload.get("bai_viet")
        note = payload.get("ghi_chu", "")
        if not isinstance(post, str) or not post.strip():
            raise WriterError("AI không trả về bài viết")
        return WriterOutput(post.strip(), note.strip() if isinstance(note, str) else "")

    def review(self, facts: PostFacts, template: str) -> list[str] | None:
        data = {"du_lieu": _facts_for_prompt(facts), "bai_viet": template}
        payload = _parse_json_object(
            self._complete(REVIEW_SYSTEM, json.dumps(data, ensure_ascii=False, indent=2))
        )
        claims: Sequence = payload.get("khong_co_nguon")
        if not isinstance(claims, list):
            raise WriterError("AI kiểm tra trả về sai định dạng")
        return [str(item) for item in claims if str(item).strip()]


def claude_writer(model: str = "claude-opus-5-5", api_key: str | None = None) -> LlmWriter:
    try:
        import anthropic
    except ImportError as exc:
        raise WriterError("Chưa cài SDK: pip install anthropic") from exc
    client = anthropic.Anthropic(api_key=api_key)  # None reads the environment

    def complete(system: str, user: str) -> str:
        try:
            response = client.beta.messages.create(
                model=model,
                max_tokens=16000,
                system=system,
                messages=[{"role": "user", "content": user}],
                output_config={"effort": "medium"},
                # A declined request is retried server-side on a fallback model.
                betas=["server-side-fallback-2026-07-01"],
                fallbacks="default",
            )
        except anthropic.AuthenticationError as exc:
            raise WriterError("API key không hợp lệ") from exc
        except anthropic.RateLimitError as exc:
            raise WriterError("Gọi AI quá nhanh, thử lại sau ít phút") from exc
        except anthropic.APIStatusError as exc:
            raise WriterError(f"Claude API lỗi {exc.status_code}: {exc.message}") from exc
        except anthropic.APIConnectionError as exc:
            raise WriterError("Không kết nối được tới Claude API") from exc
        if response.stop_reason == "refusal":
            raise WriterError("AI từ chối yêu cầu này")
        if response.stop_reason == "max_tokens":
            raise WriterError("Câu trả lời của AI bị cắt giữa chừng")
        return "".join(block.text for block in response.content if block.type == "text")

    return LlmWriter(complete, f"Claude ({model})")


def qwen_writer(base_url: str, model: str) -> LlmWriter:
    """Local llama.cpp server, reusing the loopback-only transport."""
    from .generation_provider import LoopbackOpenAITransport

    transport = LoopbackOpenAITransport(base_url)

    def complete(system: str, user: str) -> str:
        try:
            response = transport.complete({
                "model": model,
                "messages": [
                    {"role": "system", "content": system},
                    {"role": "user", "content": "/no_think\n" + user},
                ],
                "temperature": 0.5,
                "max_tokens": 900,
                "response_format": {"type": "json_object"},
            })
            return str(response["choices"][0]["message"]["content"])
        except (RuntimeError, KeyError, IndexError, TypeError) as exc:
            raise WriterError(f"Model local lỗi: {exc}") from exc

    return LlmWriter(complete, f"Local ({model})")
