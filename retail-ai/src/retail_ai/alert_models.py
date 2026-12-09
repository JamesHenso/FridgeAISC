"""Contracts shared by the expiry alert agent and its tools."""

from __future__ import annotations

from dataclasses import dataclass, field


@dataclass(frozen=True)
class AlertRule:
    severity: str
    recommended_action: str


@dataclass(frozen=True)
class LabelRule:
    label_type: str
    text_template: str


@dataclass(frozen=True)
class ExpiryPolicy:
    schema_version: int
    policy_version: str
    near_expiry_days: int
    assigned_role: str
    alerts: dict[str, AlertRule]
    labels: dict[str, LabelRule]
    source_hash: str


@dataclass(frozen=True)
class SourceProduct:
    product_id: str
    brand: str
    name: str
    package_size: str
    category: str
    unit_cost: int
    selling_price: int
    data_origin: str


@dataclass(frozen=True)
class SourceLot:
    lot_id: str
    store_id: str
    product_id: str
    quantity_on_hand: int
    received_at: str
    expiry_date: str | None
    shelf_location: str
    status: str
    data_origin: str


@dataclass(frozen=True)
class AlertSourceDataset:
    products: dict[str, SourceProduct]
    lots: tuple[SourceLot, ...]
    as_of: str
    source_hashes: dict[str, str]


@dataclass(frozen=True)
class ExpiryAlert:
    alert_id: str
    lot_id: str
    store_id: str
    product_id: str
    product_name: str
    brand: str
    package_size: str
    quantity_on_hand: int
    shelf_location: str
    expiry_date: str | None
    as_of: str
    days_to_expiry: int | None
    alert_type: str
    severity: str
    recommended_action: str
    evidence: str
    status: str = "OPEN"
    data_origin: str = "SYNTHETIC"


@dataclass(frozen=True)
class LabelTask:
    task_id: str
    alert_id: str
    lot_id: str
    store_id: str
    product_id: str
    quantity_to_label: int
    shelf_location: str
    label_type: str
    label_text: str
    expiry_date: str
    assigned_role: str
    status: str = "PENDING"
    data_origin: str = "SYNTHETIC"


@dataclass(frozen=True)
class ExpiryAgentResult:
    alerts: tuple[ExpiryAlert, ...] = field(default_factory=tuple)
    label_tasks: tuple[LabelTask, ...] = field(default_factory=tuple)
