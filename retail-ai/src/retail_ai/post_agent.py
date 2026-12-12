"""The scanning agent: look through the stock, pick the lots most worth
advertising, draft a post for each and queue the drafts for staff approval.

It only prepares drafts. Publishing stays with the staff who approve them.
"""

from __future__ import annotations

import threading
import uuid
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass, field
from typing import Iterable

from .post_facts import PostFacts
from .post_workflow import APPROVED, PostWorkflow
from .post_writer import WriterError

RUNNING, DONE, FAILED = "RUNNING", "DONE", "FAILED"
STEP_NAMES = (
    "Quét kho tìm hàng sắp hết hạn",
    "Chọn lô đáng quảng cáo nhất",
    "Viết và kiểm tra bài",
)


def choose_lots(
    lots: Iterable[PostFacts], limit: int, skip: frozenset[str] = frozenset()
) -> list[PostFacts]:
    """Most urgent first, then the most stock value at risk.

    Takes one lot per product and store so the queue is not the same product
    repeated, and skips lots that already have a draft.
    """
    ranked = sorted(
        (lot for lot in lots if lot.lot_id not in skip),
        key=lambda lot: (lot.days_left, -lot.quantity * lot.original_price, lot.lot_id),
    )
    chosen: list[PostFacts] = []
    seen: set[tuple[str, str]] = set()
    for lot in ranked:
        key = (lot.store_id, lot.product_id)
        if key in seen:
            continue
        seen.add(key)
        chosen.append(lot)
        if len(chosen) == limit:
            break
    return chosen


@dataclass
class QueueItem:
    lot: PostFacts
    state: str = "drafting"  # drafting | ready | error
    draft_id: str | None = None
    error: str = ""


@dataclass
class ScanJob:
    job_id: str
    status: str = RUNNING
    error: str = ""
    steps: list[dict] = field(default_factory=lambda: [
        {"name": name, "state": "pending", "detail": ""} for name in STEP_NAMES
    ])
    items: list[QueueItem] = field(default_factory=list)


class ScanAgent:
    def __init__(self, workflow: PostWorkflow, batch_size: int | None = None, workers: int = 5) -> None:
        self.workflow = workflow
        self.batch_size = batch_size or workflow.catalog.config.get("scan_batch_size", 5)
        self.workers = workers
        self._lock = threading.Lock()
        self._job: ScanJob | None = None
        self._thread: threading.Thread | None = None

    def start(self, style: str = "", format_id: str = "") -> dict:
        """Begin a scan in the background; a scan already running is returned as is."""
        if format_id and format_id not in self.workflow.formats:
            raise ValueError("Không có kiểu cửa hàng này")
        with self._lock:
            if self._job is None or self._job.status != RUNNING:
                self._job = ScanJob(uuid.uuid4().hex[:12])
                self._thread = threading.Thread(
                    target=self._run, args=(self._job, style.strip(), format_id), daemon=True
                )
                self._thread.start()
        return self.snapshot()

    def wait(self, timeout: float | None = None) -> None:
        thread = self._thread
        if thread is not None:
            thread.join(timeout)

    def snapshot(self) -> dict | None:
        with self._lock:
            job = self._job
            if job is None:
                return None
            return {
                "job_id": job.job_id,
                "status": job.status,
                "error": job.error,
                "steps": [dict(step) for step in job.steps],
                "items": [self._item_dict(item) for item in job.items],
            }

    def _item_dict(self, item: QueueItem) -> dict:
        shown = item.lot.placeholders()
        data = {
            "lot_id": item.lot.lot_id,
            "name": shown["ten"],
            "store": item.lot.store_name,
            "days_left": item.lot.days_left,
            "quantity": item.lot.quantity,
            "price": f"{shown['gia_goc']} → {shown['gia_giam']}",
            "state": item.state,
            "error": item.error,
            "draft_id": item.draft_id,
            "result": "",
        }
        draft = self.workflow.drafts.get(item.draft_id) if item.draft_id else None
        if draft is not None:
            if draft.status == APPROVED:
                data["result"] = "approved"
            else:
                data["result"] = "passed" if draft.current.passed else "failed"
        return data

    def _set_step(self, job: ScanJob, index: int, state: str, detail: str = "") -> None:
        with self._lock:
            job.steps[index].update(state=state, detail=detail)

    def _run(self, job: ScanJob, style: str, format_id: str) -> None:
        try:
            self._set_step(job, 0, "running")
            lots = self.workflow.catalog.eligible_lots()
            self._set_step(job, 0, "done", f"Có {len(lots)} lô còn hàng và sắp hết hạn")

            self._set_step(job, 1, "running")
            taken = frozenset(d.facts.lot_id for d in list(self.workflow.drafts.values()))
            chosen = choose_lots(lots, self.batch_size, taken)
            with self._lock:
                job.items = [QueueItem(lot) for lot in chosen]
            if not chosen:
                self._set_step(job, 1, "done", "Không còn lô nào mới cần quảng cáo")
                self._set_step(job, 2, "done", "Không có gì để viết")
            else:
                self._set_step(job, 1, "done", f"Chọn {len(chosen)} lô, gấp và nhiều hàng nhất")
                self._write_all(job, style, format_id)
            job.status = DONE
        except Exception as exc:  # any failure must end the job, or the page polls forever
            self._set_step(job, 2 if job.steps[1]["state"] == "done" else 1, "failed")
            job.error = str(exc)
            job.status = FAILED

    def _write_all(self, job: ScanJob, style: str, format_id: str) -> None:
        total = len(job.items)
        finished = 0

        def write_one(item: QueueItem) -> None:
            nonlocal finished
            try:
                draft = self.workflow.create(item.lot.lot_id, style, format_id)
                item.draft_id, item.state = draft.draft_id, "ready"
            except (WriterError, ValueError) as exc:
                item.error, item.state = str(exc), "error"
            with self._lock:
                finished += 1
                job.steps[2].update(state="running", detail=f"Xong {finished}/{total} bài")

        self._set_step(job, 2, "running", f"Xong 0/{total} bài")
        with ThreadPoolExecutor(self.workers) as pool:
            list(pool.map(write_one, job.items))
        failed = sum(item.state == "error" for item in job.items)
        detail = f"Đã soạn {total - failed}/{total} bài" + (f", {failed} bài lỗi" if failed else "")
        self._set_step(job, 2, "failed" if failed == total else "done", detail)
