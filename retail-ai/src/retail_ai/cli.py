"""Command-line interface for synthetic retail data generation."""

from __future__ import annotations

import argparse
from pathlib import Path
from typing import Sequence

from .alert_agent import ExpiryAlertAgent
from .alert_policy import load_expiry_policy
from .alert_reader import read_alert_source
from .alert_tools import RuleBasedExpiryDetectionTool, RuleBasedLabelTaskTool
from .alert_writer import write_alert_result
from .config import load_category_economics, load_product_pool, load_settings
from .generator import generate_dataset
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
    return parser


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
    raise AssertionError(f"unhandled command: {arguments.command}")
