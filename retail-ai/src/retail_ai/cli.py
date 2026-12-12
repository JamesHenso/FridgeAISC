"""Command line for the supermarket side: base data and the post flow."""

from __future__ import annotations

import argparse
import json
from datetime import date
from pathlib import Path
from typing import Sequence

from .image_pack import convert_to_webp, pack_images, remove_white_background
from .lot_simulator import run as simulate_lots
from .post_facts import format_vnd
from .post_providers import load_settings, writer_from_settings
from .post_workflow import Draft, PostWorkflow
from .post_writer import PostWriter, TemplateWriter
from .store import SeedStore
from .winmart_crawler import crawl, http_client, load_crawl_config

PROJECT_ROOT = Path(__file__).resolve().parents[2]
CONFIG = PROJECT_ROOT / "config"
DATA = PROJECT_ROOT / "data" / "winmart"
ENV_FILE = PROJECT_ROOT / ".env"  # AI key for the optional format adjustments; git-ignored
STATUS_TEXT = {
    "EXPIRED": "đã hết hạn", "EXPIRES_TODAY": "hết hạn hôm nay",
    "NEAR_EXPIRY": "cận hạn", "OK": "còn hạn",
}


def _parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="retail-ai", description="Supermarket near-expiry post flow")
    sub = parser.add_subparsers(dest="command", required=True)

    crawl_cmd = sub.add_parser("crawl-winmart", help="crawl a small WinMart product snapshot")
    crawl_cmd.add_argument("--config", type=Path, default=CONFIG / "winmart.json")
    crawl_cmd.add_argument("--output", type=Path, default=DATA)

    pack = sub.add_parser("pack-images", help="convert pictures to WebP, cut white backdrops, zip them")
    pack.add_argument("--data", type=Path, default=DATA)
    pack.add_argument("--zip", type=Path, default=PROJECT_ROOT / "data" / "share" / "winmart_images.zip")
    pack.add_argument("--quality", type=int, default=80)
    pack.add_argument("--keep-background", action="store_true", help="do not make white backdrops transparent")

    lots = sub.add_parser("simulate-lots", help="build the 3 base tables in <data>/seed with demo lots")
    lots.add_argument("--data", type=Path, default=DATA)
    lots.add_argument("--config", type=Path, default=CONFIG / "lot_simulation.json")
    lots.add_argument("--details", type=Path, default=CONFIG / "winmart_product_details.csv")
    lots.add_argument("--as-of", type=date.fromisoformat, default=None, help="YYYY-MM-DD, default today")

    def flow(name: str, help_text: str) -> argparse.ArgumentParser:
        command = sub.add_parser(name, help=help_text)
        command.add_argument("--data", type=Path, default=DATA)
        command.add_argument("--as-of", type=date.fromisoformat, default=None, help="YYYY-MM-DD, default today")
        return command

    scan = flow("scan", "list lots by expiry status")
    scan.add_argument("--store", help="branch code, e.g. 1531")
    scan.add_argument("--all", action="store_true", help="also show lots that are still fine")

    add = flow("add-lot", "enter a lot: product, branch, quantity, expiry")
    add.add_argument("--product", required=True)
    add.add_argument("--store", required=True)
    add.add_argument("--quantity", type=int, required=True)
    add.add_argument("--expiry", type=date.fromisoformat, required=True)
    add.add_argument("--price", type=int, help="original price; default the product's listed price")

    create = flow("create-post", "write a post for a near-expiry lot at a new price")
    create.add_argument("--lot", required=True)
    create.add_argument("--new-price", type=int, required=True)
    create.add_argument("--format", default="", help="template id from config/store_formats.json")
    create.add_argument("--style", default="", help="free-text style request (needs AI)")

    revise = flow("revise-post", "ask for a change to a post")
    revise.add_argument("--post", required=True)
    revise.add_argument("--message", required=True)
    revise.add_argument("--version", type=int)

    approve = flow("approve-post", "approve a post")
    approve.add_argument("--post", required=True)
    approve.add_argument("--version", type=int)
    approve.add_argument("--by", default="")

    flow("list-posts", "list saved posts")
    sub.add_parser("list-formats", help="list post templates")
    return parser


def build_writer() -> PostWriter:
    settings = load_settings(ENV_FILE)
    return writer_from_settings(settings) if settings else TemplateWriter()


def _workflow(arguments: argparse.Namespace, writer: PostWriter | None = None) -> PostWorkflow:
    config = json.loads((CONFIG / "post_writer.json").read_text(encoding="utf-8"))
    return PostWorkflow(
        SeedStore(arguments.data), writer or build_writer(), config,
        CONFIG / "store_formats.json", arguments.as_of,
    )


def _print_draft(draft: Draft) -> None:
    version = draft.current
    f = draft.facts
    print(f"Bài {draft.post_id} · lô {f.ma_lo} · {draft.status} · phiên bản {version.number}")
    print(f"{f.ten} · {format_vnd(f.gia_goc)} → {format_vnd(f.gia_moi)} (-{f.giam}%)")
    print("-" * 60)
    print(version.text)
    print("-" * 60)
    for check in version.checks:
        mark = {True: "OK ", False: "LỖI", None: "-- "}[check.passed]
        print(f"[{mark}] {check.name}" + "".join(f"\n      {p}" for p in check.problems))
    if version.note:
        print(f"Ghi chú: {version.note}")


def main(argv: Sequence[str] | None = None, writer: PostWriter | None = None) -> int:
    arguments = _parser().parse_args(argv)
    command = arguments.command
    if command == "crawl-winmart":
        config = load_crawl_config(arguments.config)
        fetch_json, fetch_bytes = http_client(config["user_agent"])
        manifest = crawl(config, arguments.output, fetch_json, fetch_bytes)
        try:
            webp = convert_to_webp(arguments.output)
            print(f"Converted {webp['converted']} pictures to WebP")
        except RuntimeError as exc:
            print(f"Pictures kept as downloaded: {exc}")
        print(f"Crawled {manifest['products']} products and {manifest['images']} images "
              f"from {manifest['stores']} stores into {arguments.output}")
        return 0
    if command == "pack-images":
        webp = convert_to_webp(arguments.data, quality=arguments.quality)
        if webp["converted"]:
            print(f"Converted {webp['converted']} pictures to WebP: "
                  f"{webp['bytes_before'] / 1e6:.1f} MB -> {webp['bytes_after'] / 1e6:.1f} MB")
        if not arguments.keep_background:
            cut = remove_white_background(arguments.data)
            print(f"Removed the white background from {len(cut['changed'])} pictures; "
                  f"kept {len(cut['skipped'])} without a white edge")
        packed = pack_images(arguments.data, arguments.zip)
        print(f"Packed {packed['files']} pictures ({packed['bytes'] / 1e6:.1f} MB) into {packed['path']}")
        return 0
    if command == "simulate-lots":
        as_of = arguments.as_of or date.today()
        result = simulate_lots(arguments.data, arguments.config, arguments.details, as_of)
        print(f"Simulated {len(result)} lots as of {as_of} into {arguments.data / 'seed'}")
        return 0
    if command == "list-formats":
        config = json.loads((CONFIG / "store_formats.json").read_text(encoding="utf-8"))
        for item in config:
            print(f"{item['id']:<15} {item['summary']}")
        return 0

    workflow = _workflow(arguments, writer)
    if command == "scan":
        posted = {d.facts.ma_lo: d.status for d in workflow.posts()}
        views = workflow.scan(arguments.store)
        if not arguments.all:
            views = [v for v in views if v.status != "OK"]
        for v in views:
            mark = posted.get(v.lot.ma_lo, "cần tạo bài" if v.postable else "")
            print(f"{v.lot.ma_lo}  {v.lot.ma_cn}  {STATUS_TEXT[v.status]:<16} {v.days_left:>3} ngày  "
                  f"{v.lot.so_luong:>3} {v.product.don_vi:<12} {format_vnd(v.lot.gia_goc):>10}  "
                  f"{v.product.ten}  {mark}")
        need = len(workflow.lots_needing_posts(arguments.store))
        print(f"{len(views)} lô · {need} lô cận hạn chưa có bài (nhập giá mới bằng create-post)")
        return 0
    if command == "add-lot":
        lot = workflow.store.add_lot(arguments.product, arguments.store, arguments.quantity,
                                     arguments.expiry, arguments.price)
        print(f"Đã thêm lô {lot.ma_lo}: {lot.so_luong} × {lot.ma_sp} tại {lot.ma_cn}, "
              f"HSD {lot.han_dung:%d/%m/%Y}, giá gốc {format_vnd(lot.gia_goc)}")
        return 0
    if command == "create-post":
        _print_draft(workflow.create(arguments.lot, arguments.new_price, arguments.format, arguments.style))
        return 0
    if command == "revise-post":
        _print_draft(workflow.revise(arguments.post, arguments.message, arguments.version))
        return 0
    if command == "approve-post":
        draft = workflow.approve(arguments.post, arguments.version, arguments.by)
        print(f"Đã duyệt bài {draft.post_id} (phiên bản {draft.approved_version})")
        return 0
    if command == "list-posts":
        for d in workflow.posts():
            print(f"{d.post_id}  {d.status:<17} lô {d.facts.ma_lo}  {d.facts.ten}  "
                  f"{format_vnd(d.facts.gia_moi)}  v{d.current.number}")
        return 0
    raise AssertionError(f"unhandled command: {command}")
