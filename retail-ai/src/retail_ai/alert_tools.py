"""Deterministic tools coordinated by the expiry alert agent."""

from __future__ import annotations

import json
from datetime import date
from typing import Protocol, Sequence

from .alert_models import AlertSourceDataset, ExpiryAlert, ExpiryPolicy, LabelTask


class ExpiryDetectionTool(Protocol):
    def detect(
        self, source: AlertSourceDataset, policy: ExpiryPolicy
    ) -> list[ExpiryAlert]: ...


class LabelTaskTool(Protocol):
    def create_tasks(
        self, alerts: Sequence[ExpiryAlert], policy: ExpiryPolicy
    ) -> list[LabelTask]: ...


class RuleBasedExpiryDetectionTool:
    def detect(
        self, source: AlertSourceDataset, policy: ExpiryPolicy
    ) -> list[ExpiryAlert]:
        as_of = date.fromisoformat(source.as_of)
        alerts: list[ExpiryAlert] = []
        for lot in sorted(source.lots, key=lambda item: item.lot_id):
            if lot.status != "ACTIVE" or lot.quantity_on_hand <= 0:
                continue

            if lot.expiry_date is None:
                days_to_expiry = None
                alert_type = "MISSING_EXPIRY"
                calculation = "expiry_date is missing"
            else:
                days_to_expiry = (date.fromisoformat(lot.expiry_date) - as_of).days
                calculation = "expiry_date - as_of"
                if days_to_expiry < 0:
                    alert_type = "EXPIRED"
                elif days_to_expiry == 0:
                    alert_type = "EXPIRES_TODAY"
                elif days_to_expiry <= policy.near_expiry_days:
                    alert_type = "NEAR_EXPIRY"
                else:
                    continue

            product = source.products[lot.product_id]
            rule = policy.alerts[alert_type]
            evidence = json.dumps(
                {
                    "as_of": source.as_of,
                    "calculation": calculation,
                    "days_to_expiry": days_to_expiry,
                    "expiry_date": lot.expiry_date,
                    "quantity_on_hand": lot.quantity_on_hand,
                },
                ensure_ascii=False,
                sort_keys=True,
                separators=(",", ":"),
            )
            alerts.append(ExpiryAlert(
                alert_id=f"ALERT_{source.as_of.replace('-', '')}_{lot.lot_id}",
                lot_id=lot.lot_id,
                store_id=lot.store_id,
                product_id=lot.product_id,
                product_name=product.name,
                brand=product.brand,
                package_size=product.package_size,
                quantity_on_hand=lot.quantity_on_hand,
                shelf_location=lot.shelf_location,
                expiry_date=lot.expiry_date,
                as_of=source.as_of,
                days_to_expiry=days_to_expiry,
                alert_type=alert_type,
                severity=rule.severity,
                recommended_action=rule.recommended_action,
                evidence=evidence,
            ))
        return alerts


class RuleBasedLabelTaskTool:
    def create_tasks(
        self, alerts: Sequence[ExpiryAlert], policy: ExpiryPolicy
    ) -> list[LabelTask]:
        tasks: list[LabelTask] = []
        for alert in sorted(alerts, key=lambda item: item.lot_id):
            rule = policy.labels.get(alert.alert_type)
            if rule is None:
                continue
            if alert.expiry_date is None:
                raise ValueError(f"label-eligible alert {alert.alert_id} has no expiry date")
            label_text = rule.text_template.format(
                expiry_date=alert.expiry_date,
                days_to_expiry=alert.days_to_expiry,
            )
            tasks.append(LabelTask(
                task_id=f"TASK_{alert.alert_id}",
                alert_id=alert.alert_id,
                lot_id=alert.lot_id,
                store_id=alert.store_id,
                product_id=alert.product_id,
                quantity_to_label=alert.quantity_on_hand,
                shelf_location=alert.shelf_location,
                label_type=rule.label_type,
                label_text=label_text,
                expiry_date=alert.expiry_date,
                assigned_role=policy.assigned_role,
            ))
        return tasks
