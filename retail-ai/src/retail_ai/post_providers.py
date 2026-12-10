"""Connect to an external model. The system owner puts the key in ``.env``;
staff using the page never see or enter it.
"""

from __future__ import annotations

import json
import os
from dataclasses import dataclass
from pathlib import Path
from typing import Mapping
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener

from .post_writer import LlmWriter, WriterError, claude_writer

MAX_RESPONSE = 2 * 1024 * 1024


@dataclass(frozen=True)
class Provider:
    name: str
    base_url: str
    default_model: str


PROVIDERS = {
    # Any reseller or service with an OpenAI-style API.
    "other": Provider("API ngoài", "", "occ/claude-haiku-5-5"),
    "gemini": Provider(
        "Google Gemini",
        "https://generativelanguage.googleapis.com/v1beta/openai",
        "gemini-flash-latest",
    ),
    "openai": Provider("OpenAI (ChatGPT)", "https://api.openai.com/v1", "gpt-4o-mini"),
    "claude": Provider("Anthropic Claude", "", "claude-sonnet-5-5"),
    "openrouter": Provider("OpenRouter", "https://openrouter.ai/api/v1", "openrouter/auto"),
}


@dataclass(frozen=True)
class AiSettings:
    provider: str
    api_key: str
    model: str
    base_url: str = ""


def parse_settings(data: dict) -> AiSettings:
    provider_id = str(data.get("provider", ""))
    provider = PROVIDERS.get(provider_id)
    if provider is None:
        raise ValueError(f"AI_PROVIDER phải là một trong: {', '.join(PROVIDERS)}")
    key = str(data.get("api_key", "")).strip()
    if len(key) < 8 or not key.isascii() or any(char.isspace() for char in key):
        raise ValueError("AI_API_KEY chưa đúng, hãy dán lại toàn bộ key")
    model = str(data.get("model", "")).strip() or provider.default_model
    if not model:
        raise ValueError("Thiếu AI_MODEL")
    base_url = provider.base_url
    if provider_id == "other":
        base_url = str(data.get("base_url", "")).strip().rstrip("/")
        parts = urlsplit(base_url)
        local = parts.hostname in {"127.0.0.1", "localhost"}
        # Plain HTTP would send the key unencrypted over the network.
        if not parts.hostname or not (
            parts.scheme == "https" or (parts.scheme == "http" and local)
        ):
            raise ValueError("AI_BASE_URL phải là địa chỉ bắt đầu bằng https://")
    return AiSettings(provider_id, key, model, base_url)


def load_settings(
    path: Path, environ: Mapping[str, str] = os.environ
) -> AiSettings | None:
    """Read the AI_* values from ``.env``; real environment variables win.

    Returns None when no key is set, raises ValueError when one is set wrongly.
    """
    values: dict[str, str] = {}
    if path.exists():
        for line in path.read_text(encoding="utf-8-sig").splitlines():
            name, separator, value = line.strip().partition("=")
            if separator and not name.startswith("#"):
                values[name.strip()] = value.strip().strip("\"'")
    values.update({k: v for k, v in environ.items() if k.startswith("AI_") and v})
    if not values.get("AI_API_KEY"):
        return None
    return parse_settings({
        "provider": values.get("AI_PROVIDER") or "other",
        "api_key": values["AI_API_KEY"],
        "model": values.get("AI_MODEL", ""),
        "base_url": values.get("AI_BASE_URL", ""),
    })


class _NoRedirect(HTTPRedirectHandler):
    """Following a redirect would resend the key to another address."""

    def redirect_request(self, *args, **kwargs):
        return None


def _explain(error: HTTPError, settings: AiSettings) -> str:
    try:
        body = json.loads(error.read(MAX_RESPONSE))
        if isinstance(body, list):  # Gemini wraps errors in an array
            body = body[0]
        detail = str(body["error"]["message"])
    except (OSError, ValueError, KeyError, IndexError, TypeError):
        detail = ""
    reason = {
        401: "API key không đúng",
        403: "API key không có quyền dùng mô hình này",
        404: f"Không tìm thấy mô hình “{settings.model}”, hãy đổi tên mô hình",
        429: "Hết hạn mức hoặc gọi quá nhanh",
    }.get(error.code, f"Nhà cung cấp AI báo lỗi {error.code}")
    detail = detail.replace(settings.api_key, "***")[:200]
    return f"{reason}. {detail}".strip()


def openai_compatible_writer(settings: AiSettings, timeout: float = 90.0) -> LlmWriter:
    opener = build_opener(_NoRedirect)

    def complete(system: str, user: str) -> str:
        # Only the fields every compatible provider accepts.
        payload = {
            "model": settings.model,
            "messages": [
                {"role": "system", "content": system},
                {"role": "user", "content": user},
            ],
        }
        request = Request(
            f"{settings.base_url}/chat/completions",
            data=json.dumps(payload).encode("utf-8"),
            headers={
                "Authorization": f"Bearer {settings.api_key}",
                "Content-Type": "application/json",
                "User-Agent": "retail-post-writer",
            },
        )
        try:
            with opener.open(request, timeout=timeout) as response:
                body = json.loads(response.read(MAX_RESPONSE))
            return str(body["choices"][0]["message"]["content"])
        except HTTPError as exc:
            raise WriterError(_explain(exc, settings)) from exc
        except (URLError, TimeoutError, OSError) as exc:
            raise WriterError("Không kết nối được tới nhà cung cấp AI") from exc
        except (ValueError, KeyError, IndexError, TypeError) as exc:
            raise WriterError("Nhà cung cấp AI trả về dữ liệu không đọc được") from exc

    name = PROVIDERS[settings.provider].name
    return LlmWriter(complete, f"{name} ({settings.model})")


def writer_from_settings(settings: AiSettings) -> LlmWriter:
    if settings.provider == "claude":
        return claude_writer(settings.model, api_key=settings.api_key)
    return openai_compatible_writer(settings)
