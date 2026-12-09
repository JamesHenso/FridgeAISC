"""Command-line interface for synthetic retail data generation."""

from __future__ import annotations

import argparse
from pathlib import Path
from typing import Sequence

from .config import load_product_pool, load_settings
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
    generate.add_argument("--output", type=Path, default=PROJECT_ROOT / "data" / "generated")
    return parser


def main(argv: Sequence[str] | None = None) -> int:
    arguments = _parser().parse_args(argv)
    if arguments.command == "generate":
        settings = load_settings(arguments.config)
        product_pool = load_product_pool(arguments.product_pool)
        dataset = generate_dataset(settings, product_pool)
        output = write_dataset(
            dataset,
            settings,
            arguments.output,
            input_hashes={
                "product_pool": sha256_file(arguments.product_pool),
                "settings": sha256_file(arguments.config),
            },
        )
        print(
            f"Generated {len(dataset.inventory_lots)} synthetic inventory lots "
            f"across {len(dataset.stores)} stores in {output}"
        )
        return 0
    raise AssertionError(f"unhandled command: {arguments.command}")

