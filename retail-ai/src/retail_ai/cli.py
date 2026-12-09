"""Command-line interface for synthetic retail data generation."""

from __future__ import annotations

import argparse
import json
import shutil
import tempfile
from pathlib import Path
from typing import Sequence

from .alert_agent import ExpiryAlertAgent
from .alert_policy import load_expiry_policy
from .alert_reader import read_alert_source
from .alert_tools import RuleBasedExpiryDetectionTool, RuleBasedLabelTaskTool
from .alert_writer import write_alert_result
from .config import load_category_economics, load_product_pool, load_settings
from .generator import generate_dataset
from .generation_evaluation import evaluate_generation, write_generation_report
from .generation_provider import LoopbackOpenAITransport, QwenRagAnswerProvider
from .generation_service import GroundedAnswerService
from .knowledge_ingestion import (
    CuratedKnowledgeIngestor,
    HtmlKnowledgeParser,
    HttpsKnowledgeFetcher,
    PdfKnowledgeParser,
    publish_directory,
)
from .knowledge_registry import load_source_registry
from .marketing_agent import NearExpiryMarketingAgent
from .marketing_policy import load_marketing_policy
from .marketing_provider import (
    DeterministicMarketingPlannerProvider,
    QwenLlamaCppPlannerProvider,
)
from .marketing_tools import DiscountSimulationTool
from .retrieval import (
    BgeM3EmbeddingProvider,
    FaissVectorIndex,
    HashEmbeddingProvider,
    InMemoryVectorIndex,
    MarketingRetrievalTool,
    load_knowledge_chunks,
)
from .retrieval_evaluation import (
    evaluate_retrieval,
    load_evaluation_cases,
    write_evaluation_report,
)
from .writers import sha256_file, write_dataset


PROJECT_ROOT = Path(__file__).resolve().parents[2]


def _parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="retail-ai", description="Synthetic retail expiry data tools")
    subcommands = parser.add_subparsers(dest="command", required=True)
    generate = subcommands.add_parser("generate", help="generate the configured synthetic dataset")
    generate.add_argument("--config", type=Path, default=PROJECT_ROOT / "config" / "settings.json")
    generate.add_argument(
        "--product-pool", type=Path, default=PROJECT_ROOT / "config" / "product_pool.json"
    )
    generate.add_argument(
        "--category-economics",
        type=Path,
        default=PROJECT_ROOT / "config" / "category_economics.json",
    )
    generate.add_argument("--output", type=Path, default=PROJECT_ROOT / "data" / "generated")
    alerts = subcommands.add_parser("alerts", help="detect expiry alerts and propose label tasks")
    alerts.add_argument("--input", type=Path, default=PROJECT_ROOT / "data" / "generated")
    alerts.add_argument("--policy", type=Path, default=PROJECT_ROOT / "config" / "expiry_policy.json")
    alerts.add_argument("--output", type=Path, default=PROJECT_ROOT / "data" / "alerts")
    knowledge_build = subcommands.add_parser(
        "knowledge-build", help="crawl the reviewed marketing allowlist and build a local index"
    )
    knowledge_build.add_argument(
        "--sources", type=Path, default=PROJECT_ROOT / "config" / "marketing_sources.json"
    )
    knowledge_build.add_argument(
        "--output", type=Path, default=PROJECT_ROOT / "data" / "knowledge"
    )
    knowledge_build.add_argument("--embedding", choices=("hash", "bge-m3"), default="hash")
    knowledge_query = subcommands.add_parser(
        "knowledge-query", help="query the built marketing knowledge with citations"
    )
    knowledge_query.add_argument(
        "--knowledge", type=Path, default=PROJECT_ROOT / "data" / "knowledge"
    )
    knowledge_query.add_argument("--query", required=True)
    knowledge_query.add_argument("--limit", type=int, default=5)
    knowledge_query.add_argument("--embedding", choices=("hash", "bge-m3"), default="hash")
    retrieval_eval = subcommands.add_parser(
        "retrieval-eval", help="run the reviewed bilingual retrieval query set"
    )
    retrieval_eval.add_argument(
        "--queries",
        type=Path,
        default=PROJECT_ROOT / "config" / "marketing_retrieval_queries.json",
    )
    retrieval_eval.add_argument(
        "--knowledge", type=Path, default=PROJECT_ROOT / "data" / "knowledge"
    )
    retrieval_eval.add_argument("--embedding", choices=("hash", "bge-m3"), default="hash")
    retrieval_eval.add_argument("--limit", type=int, default=5)
    retrieval_eval.add_argument("--report", type=Path, required=True)
    rag_answer = subcommands.add_parser(
        "rag-answer", help="answer one marketing question from retrieved evidence"
    )
    rag_answer.add_argument(
        "--knowledge", type=Path, default=PROJECT_ROOT / "data" / "knowledge"
    )
    rag_answer.add_argument("--query", required=True)
    rag_answer.add_argument("--language", required=True)
    rag_answer.add_argument("--limit", type=int, default=3)
    rag_answer.add_argument("--embedding", choices=("hash", "bge-m3"), default="bge-m3")
    rag_answer.add_argument("--base-url", default="http://127.0.0.1:8080")
    rag_answer.add_argument("--model-label", default="Qwen3-4B-Q5_K_M")
    rag_answer.add_argument("--timeout", type=float, default=120.0)
    rag_answer.add_argument("--report", type=Path)
    generation_eval = subcommands.add_parser(
        "generation-eval", help="benchmark grounded answers on reviewed queries"
    )
    generation_eval.add_argument(
        "--queries",
        type=Path,
        default=PROJECT_ROOT / "config" / "marketing_retrieval_queries.json",
    )
    generation_eval.add_argument(
        "--knowledge", type=Path, default=PROJECT_ROOT / "data" / "knowledge-bge-m3"
    )
    generation_eval.add_argument(
        "--embedding", choices=("hash", "bge-m3"), default="bge-m3"
    )
    generation_eval.add_argument("--limit", type=int, default=3)
    generation_eval.add_argument("--base-url", default="http://127.0.0.1:8080")
    generation_eval.add_argument("--model-label", default="Qwen3-4B-Q5_K_M")
    generation_eval.add_argument("--timeout", type=float, default=120.0)
    generation_eval.add_argument("--hardware", default="unknown")
    generation_eval.add_argument("--runtime-label", default="llama.cpp")
    generation_eval.add_argument("--report", type=Path, required=True)
    marketing_demo = subcommands.add_parser(
        "marketing-demo", help="run alert, retrieval, discount, and pending-proposal flow"
    )
    marketing_demo.add_argument("--input", type=Path, default=PROJECT_ROOT / "data" / "generated")
    marketing_demo.add_argument(
        "--expiry-policy", type=Path, default=PROJECT_ROOT / "config" / "expiry_policy.json"
    )
    marketing_demo.add_argument(
        "--marketing-policy", type=Path, default=PROJECT_ROOT / "config" / "marketing_policy.json"
    )
    marketing_demo.add_argument(
        "--knowledge", type=Path, default=PROJECT_ROOT / "data" / "knowledge"
    )
    marketing_demo.add_argument("--embedding", choices=("hash", "bge-m3"), default="hash")
    marketing_demo.add_argument(
        "--planner", choices=("deterministic", "qwen"), default="deterministic"
    )
    marketing_demo.add_argument("--model", type=Path)
    marketing_demo.add_argument("--report", type=Path)
    return parser


def _embedding_provider(name: str):
    if name == "hash":
        return HashEmbeddingProvider()
    if name == "bge-m3":
        return BgeM3EmbeddingProvider()
    raise ValueError(f"unsupported embedding provider: {name}")


def _build_retrieval_tool(knowledge: Path, embedding: str) -> MarketingRetrievalTool:
    provider = _embedding_provider(embedding)
    if embedding == "hash":
        index = InMemoryVectorIndex.load(knowledge / "index.json")
    else:
        index = FaissVectorIndex.load(knowledge / "faiss-index")
    return MarketingRetrievalTool(provider, index)


def _generation_provider(base_url: str, model_label: str, timeout: float):
    transport = LoopbackOpenAITransport(base_url, timeout_seconds=timeout)
    return QwenRagAnswerProvider(transport, model=model_label)


def _finalize_knowledge_manifest(knowledge: Path, embedding: str) -> None:
    manifest_path = knowledge / "manifest.json"
    payload = json.loads(manifest_path.read_text(encoding="utf-8"))
    files = {
        str(path.relative_to(knowledge)): sha256_file(path)
        for path in sorted(knowledge.rglob("*"))
        if path.is_file() and path != manifest_path
    }
    payload["embedding_provider"] = embedding
    payload["files"] = files
    manifest_path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
        newline="\n",
    )


def _write_demo_report(path: Path, proposal) -> None:
    citation = proposal.citations[0]
    discount = proposal.selected_discount
    content = f"""# Near-Expiry Marketing Agent Demo

- Data origin: `{proposal.data_origin}`
- Proposal: `{proposal.proposal_id}`
- Status: `{proposal.status}`
- Alert: `{proposal.alert_id}`
- Product: `{proposal.product_id}`
- Lot: `{proposal.lot_id}`
- Store: `{proposal.store_id}`

## Recommendation

**{proposal.headline}**

{proposal.body}

{proposal.rationale}

## Discount evidence

- Discount: {discount.discount_percent}%
- Original unit price: {discount.original_unit_price} {discount.currency}
- Discounted unit price: {discount.discounted_unit_price} {discount.currency}
- Unit cost: {discount.unit_cost} {discount.currency}
- Unit margin: {discount.unit_margin} {discount.currency}
- Margin rate: {discount.margin_rate:.4f}

## Citation

[{citation.source_title}]({citation.source_url}) — {citation.publisher}, chunk `{citation.chunk_id}`.

This command only creates a pending proposal. It does not publish, notify, change inventory, or execute a promotion.
"""
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8", newline="\n")


def _render_grounded_answer(answer) -> str:
    citation_lines = [
        (
            f"- [{citation.chunk_id}] {citation.source_title} — "
            f"{citation.publisher}: {citation.source_url}"
        )
        for citation in answer.citations
    ]
    evidence_lines = [
        (
            f"- Hạng {item.rank}; score={item.score:.4f}; "
            f"chunk={item.chunk.chunk_id}; source={item.chunk.source_url}"
        )
        for item in answer.evidence
    ]
    usage = answer.usage
    return "\n".join([
        "BÁO CÁO TRẢ LỜI RAG",
        "",
        "CÂU HỎI",
        answer.query,
        "",
        f"Ngôn ngữ: {answer.language}",
        f"Model: {answer.model}",
        "",
        "CÂU TRẢ LỜI",
        answer.answer,
        "",
        "CITATION ĐÃ XÁC THỰC",
        *citation_lines,
        "",
        "EVIDENCE ĐÃ RETRIEVE",
        *evidence_lines,
        "",
        "TOKEN USAGE",
        f"Prompt tokens: {usage.prompt_tokens}",
        f"Completion tokens: {usage.completion_tokens}",
        f"Total tokens: {usage.total_tokens}",
        "",
    ])


def _write_grounded_answer(path: Path, answer) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(_render_grounded_answer(answer), encoding="utf-8", newline="\n")


def main(argv: Sequence[str] | None = None) -> int:
    arguments = _parser().parse_args(argv)
    if arguments.command == "generate":
        settings = load_settings(arguments.config)
        product_pool = load_product_pool(arguments.product_pool)
        category_economics = load_category_economics(arguments.category_economics)
        dataset = generate_dataset(settings, product_pool, category_economics)
        output = write_dataset(
            dataset,
            settings,
            arguments.output,
            input_hashes={
                "product_pool": sha256_file(arguments.product_pool),
                "settings": sha256_file(arguments.config),
                "category_economics": sha256_file(arguments.category_economics),
            },
        )
        print(
            f"Generated {len(dataset.inventory_lots)} synthetic inventory lots "
            f"across {len(dataset.stores)} stores in {output}"
        )
        return 0
    if arguments.command == "alerts":
        source_path = arguments.input.resolve()
        output_path = arguments.output.resolve()
        if output_path == source_path or output_path.is_relative_to(source_path):
            raise ValueError("alert output must be outside the source directory")
        policy = load_expiry_policy(arguments.policy)
        source = read_alert_source(source_path)
        agent = ExpiryAlertAgent(
            RuleBasedExpiryDetectionTool(),
            RuleBasedLabelTaskTool(),
        )
        result = agent.run(source, policy)
        output = write_alert_result(result, source, policy, output_path)
        print(
            f"Created {len(result.alerts)} expiry alerts and "
            f"{len(result.label_tasks)} pending label tasks in {output}"
        )
        return 0
    if arguments.command == "knowledge-build":
        sources = load_source_registry(arguments.sources)
        output_path = arguments.output.resolve()
        output_path.parent.mkdir(parents=True, exist_ok=True)
        workspace = Path(tempfile.mkdtemp(
            prefix=f".{output_path.name}.complete-build-",
            dir=output_path.parent,
        ))
        staged_output = workspace / "knowledge"
        try:
            ingestor = CuratedKnowledgeIngestor(
                HttpsKnowledgeFetcher(),
                {"html": HtmlKnowledgeParser(), "pdf": PdfKnowledgeParser()},
            )
            manifest = ingestor.build(sources, staged_output)
            chunks = load_knowledge_chunks(staged_output / "chunks.jsonl")
            provider = _embedding_provider(arguments.embedding)
            if arguments.embedding == "hash":
                index = InMemoryVectorIndex()
                index.build(chunks, provider.embed([chunk.text for chunk in chunks]))
                index.save(staged_output / "index.json")
            else:
                index = FaissVectorIndex()
                index.build(chunks, provider.embed([chunk.text for chunk in chunks]))
                index.save(staged_output / "faiss-index")
            _finalize_knowledge_manifest(staged_output, arguments.embedding)
            publish_directory(staged_output, output_path)
        finally:
            if workspace.exists():
                shutil.rmtree(workspace)
        print(
            f"Crawled {manifest.source_count} reviewed sources into "
            f"{manifest.chunk_count} cited chunks in {output_path}"
        )
        return 0
    if arguments.command == "knowledge-query":
        tool = _build_retrieval_tool(arguments.knowledge.resolve(), arguments.embedding)
        for position, hit in enumerate(tool.search(arguments.query, arguments.limit), start=1):
            print(
                f"[{position}] score={hit.score:.4f} chunk={hit.chunk.chunk_id} "
                f"source={hit.chunk.source_url}\n{hit.chunk.text}\n"
            )
        return 0
    if arguments.command == "retrieval-eval":
        cases = load_evaluation_cases(arguments.queries)
        tool = _build_retrieval_tool(arguments.knowledge.resolve(), arguments.embedding)
        result = evaluate_retrieval(cases, tool, limit=arguments.limit)
        model = "BAAI/bge-m3" if arguments.embedding == "bge-m3" else "hash-lexical-baseline"
        report = write_evaluation_report(
            result,
            arguments.report.resolve(),
            metadata={"embedding": arguments.embedding, "model": model},
        )
        print(
            f"Hit@{result.limit}: {result.hit_count}/{result.case_count}; "
            f"report: {report}"
        )
        return 0
    if arguments.command == "rag-answer":
        retrieval = _build_retrieval_tool(
            arguments.knowledge.resolve(), arguments.embedding
        )
        provider = _generation_provider(
            arguments.base_url, arguments.model_label, arguments.timeout
        )
        answer = GroundedAnswerService(retrieval, provider).answer(
            arguments.query, arguments.language, limit=arguments.limit
        )
        print(answer.answer)
        for citation in answer.citations:
            print(
                f"Citation: {citation.source_url} "
                f"({citation.publisher}; {citation.chunk_id})"
            )
        print(
            f"Usage: prompt={answer.usage.prompt_tokens}; "
            f"completion={answer.usage.completion_tokens}; "
            f"total={answer.usage.total_tokens}"
        )
        if arguments.report is not None:
            _write_grounded_answer(arguments.report.resolve(), answer)
            print(f"Report: {arguments.report.resolve()}")
        return 0
    if arguments.command == "generation-eval":
        cases = load_evaluation_cases(arguments.queries)
        retrieval = _build_retrieval_tool(
            arguments.knowledge.resolve(), arguments.embedding
        )
        provider = _generation_provider(
            arguments.base_url, arguments.model_label, arguments.timeout
        )
        service = GroundedAnswerService(retrieval, provider)
        result = evaluate_generation(cases, service, limit=arguments.limit)
        report = write_generation_report(
            result,
            arguments.report.resolve(),
            metadata={
                "embedding": arguments.embedding,
                "generation_model": arguments.model_label,
                "hardware": arguments.hardware,
                "runtime": arguments.runtime_label,
            },
        )
        print(f"Generation success: {result.success_count}/{result.case_count}")
        print(
            "Expected-source citation: "
            f"{result.expected_source_citation_count}/{result.case_count}"
        )
        print(f"Report: {report}")
        return 0
    if arguments.command == "marketing-demo":
        source = read_alert_source(arguments.input.resolve())
        expiry_policy = load_expiry_policy(arguments.expiry_policy)
        marketing_policy = load_marketing_policy(arguments.marketing_policy)
        alerts = RuleBasedExpiryDetectionTool().detect(source, expiry_policy)
        discount_tool = DiscountSimulationTool()
        eligible = []
        for alert in alerts:
            if alert.alert_type not in marketing_policy.allowed_alert_types:
                continue
            product = source.products[alert.product_id]
            if discount_tool.simulate(alert, product, marketing_policy).candidates:
                eligible.append((alert, product))
        if not eligible:
            raise ValueError("generated source contains no marketing-eligible alert")
        retrieval = _build_retrieval_tool(arguments.knowledge.resolve(), arguments.embedding)
        if arguments.planner == "deterministic":
            planner = DeterministicMarketingPlannerProvider()
        else:
            if arguments.model is None:
                raise ValueError("--model is required when --planner=qwen")
            planner = QwenLlamaCppPlannerProvider(arguments.model)
        agent = NearExpiryMarketingAgent(retrieval, discount_tool, planner)
        alert, product = eligible[0]
        proposal = agent.recommend(alert, product, marketing_policy)
        discount = proposal.selected_discount
        citation = proposal.citations[0]
        print(f"Proposal: {proposal.proposal_id}")
        print(f"Status: {proposal.status}")
        print(f"Synthetic input: {proposal.data_origin}")
        print(f"Draft: {proposal.headline} — {proposal.body}")
        print(
            "Discount evidence: "
            f"{discount.discount_percent}% => {discount.discounted_unit_price} {discount.currency}; "
            f"unit margin={discount.unit_margin}; margin rate={discount.margin_rate:.4f}"
        )
        print(f"Citation: {citation.source_url} ({citation.chunk_id})")
        print("No action was executed or published; manager approval is still required.")
        if arguments.report is not None:
            _write_demo_report(arguments.report.resolve(), proposal)
            print(f"Report: {arguments.report.resolve()}")
        return 0
    raise AssertionError(f"unhandled command: {arguments.command}")
