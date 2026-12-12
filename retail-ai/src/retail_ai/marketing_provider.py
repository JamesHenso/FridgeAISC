"""Planner-provider interface and a lazy local Qwen llama.cpp adapter."""

from __future__ import annotations

import json
from dataclasses import asdict
from pathlib import Path
from typing import Any, Protocol

from .marketing_models import CAMPAIGN_ANGLES, PlannerContext, PlannerDecision


class MarketingPlannerProvider(Protocol):
    def plan(self, context: PlannerContext) -> PlannerDecision: ...


class DeterministicMarketingPlannerProvider:
    """Offline planner used to verify orchestration without claiming LLM output."""

    def plan(self, context: PlannerContext) -> PlannerDecision:
        if not context.retrieved_chunks or not context.discount_candidates:
            raise ValueError("deterministic planner requires retrieval and discount tool outputs")
        chunk = context.retrieved_chunks[0]
        discount = max(
            context.discount_candidates,
            key=lambda candidate: candidate.discount_percent,
        )
        return PlannerDecision(
            strategy_chunk_id=chunk.chunk_id,
            discount_percent=discount.discount_percent,
            campaign_angle="WASTE_REDUCTION",
        )


class QwenLlamaCppPlannerProvider:
    """Generate structured plans locally; no API key or network call is used."""

    def __init__(
        self,
        model_path: str | Path,
        *,
        context_size: int = 8192,
        gpu_layers: int = -1,
        temperature: float = 0.1,
    ) -> None:
        if context_size <= 0 or gpu_layers < -1 or not 0 <= temperature <= 2:
            raise ValueError("invalid llama.cpp configuration")
        self.model_path = Path(model_path)
        self.context_size = context_size
        self.gpu_layers = gpu_layers
        self.temperature = temperature
        self._model: Any | None = None

    def _load_model(self) -> Any:
        if self._model is None:
            if not self.model_path.is_file():
                raise ValueError(f"Qwen GGUF model does not exist: {self.model_path}")
            try:
                from llama_cpp import Llama
            except ImportError as exc:
                raise RuntimeError(
                    "local Qwen support is not installed; install llama-cpp-python"
                ) from exc
            self._model = Llama(
                model_path=str(self.model_path),
                n_ctx=self.context_size,
                n_gpu_layers=self.gpu_layers,
                verbose=False,
            )
        return self._model

    def plan(self, context: PlannerContext) -> PlannerDecision:
        prompt = self._prompt(context)
        response = self._load_model().create_chat_completion(
            messages=[
                {
                    "role": "system",
                    "content": (
                        "Return JSON only. Select exactly one supplied chunk_id and one "
                        "supplied discount_percent. Select campaign_angle from exactly one of: "
                        f"{', '.join(CAMPAIGN_ANGLES)}. Do not generate customer-facing prose."
                    ),
                },
                {"role": "user", "content": prompt},
            ],
            temperature=self.temperature,
            response_format={"type": "json_object"},
        )
        try:
            content = response["choices"][0]["message"]["content"]
        except (KeyError, IndexError, TypeError) as exc:
            raise ValueError("planner response has no assistant content") from exc
        return self.parse_response(content)

    @staticmethod
    def _prompt(context: PlannerContext) -> str:
        payload = {
            "alert_facts": context.alert_facts,
            "retrieved_strategies": [
                {
                    "chunk_id": chunk.chunk_id,
                    "heading": chunk.heading,
                    "text": chunk.text,
                    "source_url": chunk.source_url,
                }
                for chunk in context.retrieved_chunks
            ],
            "discount_candidates": [asdict(item) for item in context.discount_candidates],
        }
        return json.dumps(payload, ensure_ascii=False, sort_keys=True)

    @staticmethod
    def parse_response(content: str) -> PlannerDecision:
        try:
            payload = json.loads(content)
            expected_fields = {
                "strategy_chunk_id", "discount_percent", "campaign_angle"
            }
            if not isinstance(payload, dict) or set(payload) != expected_fields:
                raise ValueError("response must contain exactly the controlled fields")
            values = {
                "strategy_chunk_id": payload["strategy_chunk_id"],
                "discount_percent": payload["discount_percent"],
                "campaign_angle": payload["campaign_angle"],
            }
        except (json.JSONDecodeError, KeyError, TypeError, ValueError) as exc:
            raise ValueError(f"invalid planner response: {exc}") from exc
        for name in ("strategy_chunk_id", "campaign_angle"):
            if not isinstance(values[name], str) or not values[name].strip():
                raise ValueError(f"invalid planner response: {name} must be non-empty text")
        if type(values["discount_percent"]) is not int:
            raise ValueError("invalid planner response: discount_percent must be an integer")
        if values["campaign_angle"] not in CAMPAIGN_ANGLES:
            raise ValueError("invalid planner response: unsupported campaign_angle")
        return PlannerDecision(**values)


__all__ = [
    "DeterministicMarketingPlannerProvider",
    "MarketingPlannerProvider",
    "QwenLlamaCppPlannerProvider",
]
