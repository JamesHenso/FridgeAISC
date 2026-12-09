"""Allowlist-only fetch, parse, chunk, and snapshot pipeline."""

from __future__ import annotations

import hashlib
import json
import os
import re
import shutil
import subprocess
import tempfile
import time
from dataclasses import asdict
from datetime import datetime, timezone
from html.parser import HTMLParser
from pathlib import Path
from typing import Callable, Mapping, Protocol, Sequence
from urllib.error import HTTPError, URLError
from urllib.parse import urlparse
from urllib.request import Request, urlopen

from .knowledge_models import (
    FetchedResource,
    KnowledgeChunk,
    KnowledgeManifest,
    KnowledgeSource,
    ParsedSection,
)


class KnowledgeFetcher(Protocol):
    def fetch(self, source: KnowledgeSource) -> FetchedResource: ...


class KnowledgeParser(Protocol):
    def parse(self, content: bytes) -> list[ParsedSection]: ...


class HttpsKnowledgeFetcher:
    RETRYABLE_HTTP_CODES = {429, 500, 502, 503, 504}

    def __init__(
        self,
        *,
        timeout_seconds: int = 30,
        maximum_bytes: int = 25_000_000,
        retry_attempts: int = 3,
        retry_backoff_seconds: float = 1.0,
        open_url=None,
        sleep=None,
    ) -> None:
        if timeout_seconds <= 0 or maximum_bytes <= 0:
            raise ValueError("timeout_seconds and maximum_bytes must be positive")
        if retry_attempts <= 0 or retry_backoff_seconds < 0:
            raise ValueError("retry configuration is invalid")
        self.timeout_seconds = timeout_seconds
        self.maximum_bytes = maximum_bytes
        self.retry_attempts = retry_attempts
        self.retry_backoff_seconds = retry_backoff_seconds
        self.open_url = open_url or urlopen
        self.sleep = sleep or time.sleep

    def fetch(self, source: KnowledgeSource) -> FetchedResource:
        request = Request(
            source.url,
            headers={"User-Agent": "FridgeAISC-ResearchBot/1.0 (+local academic RAG)"},
        )
        content: bytes | None = None
        for attempt in range(1, self.retry_attempts + 1):
            try:
                with self.open_url(request, timeout=self.timeout_seconds) as response:
                    final_url = response.geturl() if hasattr(response, "geturl") else source.url
                    requested = urlparse(source.url)
                    resolved = urlparse(final_url)
                    if (
                        resolved.scheme != "https"
                        or resolved.hostname != requested.hostname
                    ):
                        raise ValueError(
                            f"source {source.source_id} redirected to unreviewed host: "
                            f"{final_url}"
                        )
                    if resolved.path.rstrip("/") != requested.path.rstrip("/"):
                        raise ValueError(
                            f"source {source.source_id} redirected away from reviewed path: "
                            f"{final_url}"
                        )
                    content = response.read(self.maximum_bytes + 1)
                break
            except HTTPError as exc:
                retryable = exc.code in self.RETRYABLE_HTTP_CODES
                if not retryable or attempt == self.retry_attempts:
                    raise ValueError(
                        f"source {source.source_id} fetch failed with HTTP {exc.code}"
                    ) from exc
            except (URLError, TimeoutError) as exc:
                if attempt == self.retry_attempts:
                    raise ValueError(
                        f"source {source.source_id} fetch failed after "
                        f"{self.retry_attempts} attempts: {exc}"
                    ) from exc
            self.sleep(self.retry_backoff_seconds * (2 ** (attempt - 1)))
        assert content is not None
        if not content:
            raise ValueError(f"source {source.source_id} returned empty content")
        if len(content) > self.maximum_bytes:
            raise ValueError(f"source {source.source_id} exceeds maximum download size")
        return FetchedResource(
            content=content,
            retrieved_at=datetime.now(timezone.utc).isoformat(timespec="seconds"),
        )


class _ReadableHtmlExtractor(HTMLParser):
    BLOCKS = {"h1", "h2", "h3", "h4", "p", "li"}
    IGNORED = {"script", "style", "nav", "header", "footer", "form", "svg", "noscript"}

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.ignored_depth = 0
        self.active_tag: str | None = None
        self.buffer: list[str] = []
        self.heading = "Overview"
        self.primary_depth = 0
        self.sections: list[tuple[bool, ParsedSection]] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        if tag in self.IGNORED:
            self.ignored_depth += 1
            return
        if self.ignored_depth == 0 and tag in {"main", "article"}:
            self.primary_depth += 1
        if self.ignored_depth == 0 and tag in self.BLOCKS:
            self.active_tag = tag
            self.buffer = []

    def handle_endtag(self, tag: str) -> None:
        if tag in self.IGNORED and self.ignored_depth:
            self.ignored_depth -= 1
            return
        if self.ignored_depth == 0 and tag in {"main", "article"}:
            self.primary_depth = max(0, self.primary_depth - 1)
            return
        if self.ignored_depth or tag != self.active_tag:
            return
        text = _normalize_text(" ".join(self.buffer))
        if text:
            if tag.startswith("h"):
                self.heading = text
            else:
                self.sections.append((
                    self.primary_depth > 0,
                    ParsedSection(self.heading, text),
                ))
        self.active_tag = None
        self.buffer = []

    def handle_data(self, data: str) -> None:
        if self.ignored_depth == 0 and self.active_tag is not None:
            self.buffer.append(data)


class HtmlKnowledgeParser:
    def parse(self, content: bytes) -> list[ParsedSection]:
        extractor = _ReadableHtmlExtractor()
        extractor.feed(content.decode("utf-8", errors="replace"))
        primary = [section for is_primary, section in extractor.sections if is_primary]
        sections = primary or [section for _is_primary, section in extractor.sections]
        if not sections:
            raise ValueError("HTML source contains no readable sections")
        return sections


class PdfKnowledgeParser:
    def __init__(self, extractor: Callable[[bytes], str] | None = None) -> None:
        self.extractor = extractor or _pdftotext

    def parse(self, content: bytes) -> list[ParsedSection]:
        text = self.extractor(content)
        paragraphs = [_normalize_text(part) for part in re.split(r"\n\s*\n", text)]
        heading = "Overview"
        sections: list[ParsedSection] = []
        for paragraph in paragraphs:
            if not paragraph:
                continue
            if _looks_like_heading(paragraph):
                heading = paragraph
            else:
                sections.append(ParsedSection(heading, paragraph))
        if not sections:
            raise ValueError("PDF source contains no readable sections")
        return sections


def _pdftotext(content: bytes) -> str:
    with tempfile.NamedTemporaryFile(suffix=".pdf") as source:
        source.write(content)
        source.flush()
        try:
            result = subprocess.run(
                ["pdftotext", "-layout", source.name, "-"],
                check=True,
                capture_output=True,
            )
        except (FileNotFoundError, subprocess.CalledProcessError) as exc:
            raise ValueError(f"cannot parse PDF with pdftotext: {exc}") from exc
    return result.stdout.decode("utf-8", errors="replace")


def _normalize_text(value: str) -> str:
    return re.sub(r"\s+", " ", value).strip()


def _looks_like_heading(paragraph: str) -> bool:
    return (
        "\n" not in paragraph
        and len(paragraph) <= 120
        and len(paragraph.split()) <= 12
        and paragraph[-1:] not in {".", "!", "?", ";", ":"}
    )


def _split_text(text: str, maximum: int) -> list[str]:
    if len(text) <= maximum:
        return [text]
    sentences = re.split(r"(?<=[.!?])\s+", text)
    parts: list[str] = []
    current = ""
    for sentence in sentences:
        if len(sentence) > maximum:
            if current:
                parts.append(current)
                current = ""
            parts.extend(sentence[index:index + maximum] for index in range(0, len(sentence), maximum))
        elif not current:
            current = sentence
        elif len(current) + 1 + len(sentence) <= maximum:
            current = f"{current} {sentence}"
        else:
            parts.append(current)
            current = sentence
    if current:
        parts.append(current)
    return parts


class CuratedKnowledgeIngestor:
    def __init__(
        self,
        fetcher: KnowledgeFetcher,
        parsers: Mapping[str, KnowledgeParser],
        *,
        max_chunk_characters: int = 1800,
    ) -> None:
        if max_chunk_characters < 100:
            raise ValueError("max_chunk_characters must be at least 100")
        self.fetcher = fetcher
        self.parsers = dict(parsers)
        self.max_chunk_characters = max_chunk_characters

    def build(
        self,
        sources: Sequence[KnowledgeSource],
        output_dir: str | Path,
    ) -> KnowledgeManifest:
        if not sources:
            raise ValueError("at least one knowledge source is required")
        output = Path(output_dir).resolve()
        output.parent.mkdir(parents=True, exist_ok=True)
        stage = Path(tempfile.mkdtemp(prefix=f".{output.name}.stage-", dir=output.parent))
        try:
            raw_dir = stage / "raw"
            raw_dir.mkdir()
            chunks: list[KnowledgeChunk] = []
            for source in sorted(sources, key=lambda item: item.source_id):
                parser = self.parsers.get(source.format)
                if parser is None:
                    raise ValueError(f"no parser configured for {source.format}")
                resource = self.fetcher.fetch(source)
                if not resource.content:
                    raise ValueError(f"source {source.source_id} returned empty content")
                content_hash = hashlib.sha256(resource.content).hexdigest()
                (raw_dir / f"{source.source_id}.{source.format}").write_bytes(resource.content)
                sections = parser.parse(resource.content)
                if source.include_headings:
                    allowed = {heading.casefold() for heading in source.include_headings}
                    sections = [
                        section for section in sections
                        if section.heading.casefold() in allowed
                    ]
                    if not sections:
                        raise ValueError(
                            f"source {source.source_id} contains none of its reviewed headings"
                        )
                chunks.extend(self._chunks(source, resource, sections, content_hash))
            if not chunks:
                raise ValueError("knowledge build produced no chunks")
            chunks.sort(key=lambda item: (item.source_id, item.chunk_id))
            chunks_path = stage / "chunks.jsonl"
            with chunks_path.open("w", encoding="utf-8", newline="\n") as stream:
                for chunk in chunks:
                    stream.write(json.dumps(asdict(chunk), ensure_ascii=False, sort_keys=True) + "\n")
            files = {
                "chunks.jsonl": hashlib.sha256(chunks_path.read_bytes()).hexdigest(),
                **{
                    f"raw/{path.name}": hashlib.sha256(path.read_bytes()).hexdigest()
                    for path in sorted(raw_dir.iterdir())
                },
            }
            manifest = KnowledgeManifest(
                schema_version=1,
                source_count=len(sources),
                chunk_count=len(chunks),
                source_ids=tuple(sorted(source.source_id for source in sources)),
                files=dict(sorted(files.items())),
            )
            (stage / "manifest.json").write_text(
                json.dumps(asdict(manifest), ensure_ascii=False, indent=2, sort_keys=True) + "\n",
                encoding="utf-8",
                newline="\n",
            )
            publish_directory(stage, output)
            return manifest
        finally:
            if stage.exists():
                shutil.rmtree(stage)

    def _chunks(
        self,
        source: KnowledgeSource,
        resource: FetchedResource,
        sections: Sequence[ParsedSection],
        content_hash: str,
    ) -> list[KnowledgeChunk]:
        chunks: list[KnowledgeChunk] = []
        sequence = 0
        for section in sections:
            heading = _normalize_text(section.heading) or "Overview"
            for part in _split_text(_normalize_text(section.text), self.max_chunk_characters):
                sequence += 1
                text = f"{heading}\n\n{part}"
                identity = f"{source.source_id}\0{sequence}\0{text}".encode("utf-8")
                chunks.append(KnowledgeChunk(
                    chunk_id=f"CHK_{hashlib.sha256(identity).hexdigest()[:24]}",
                    source_id=source.source_id,
                    source_title=source.title,
                    publisher=source.publisher,
                    source_url=source.url,
                    source_type=source.source_type,
                    language=source.language,
                    published_at=source.published_at,
                    retrieved_at=resource.retrieved_at,
                    content_sha256=content_hash,
                    heading=heading,
                    text=text,
                ))
        return chunks


def publish_directory(stage: Path, output: Path) -> None:
    if output.exists() and not output.is_dir():
        raise ValueError(f"knowledge output exists and is not a directory: {output}")
    backup: Path | None = None
    try:
        if output.exists():
            backup = Path(tempfile.mkdtemp(prefix=f".{output.name}.backup-", dir=output.parent))
            backup.rmdir()
            os.replace(output, backup)
        os.replace(stage, output)
    except Exception:
        if backup is not None and backup.exists() and not output.exists():
            os.replace(backup, output)
        raise
    else:
        if backup is not None:
            shutil.rmtree(backup)


__all__ = [
    "CuratedKnowledgeIngestor", "FetchedResource", "HtmlKnowledgeParser",
    "HttpsKnowledgeFetcher", "PdfKnowledgeParser", "publish_directory",
]
