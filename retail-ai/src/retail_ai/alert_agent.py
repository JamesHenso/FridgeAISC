"""Coordinator for deterministic expiry detection and label-task tools."""

from __future__ import annotations

from .alert_models import AlertSourceDataset, ExpiryAgentResult, ExpiryPolicy
from .alert_tools import ExpiryDetectionTool, LabelTaskTool


class ExpiryAlertAgent:
    def __init__(self, detector: ExpiryDetectionTool, labeler: LabelTaskTool) -> None:
        self._detector = detector
        self._labeler = labeler

    def run(
        self, source: AlertSourceDataset, policy: ExpiryPolicy
    ) -> ExpiryAgentResult:
        alerts = self._detector.detect(source, policy)
        label_tasks = self._labeler.create_tasks(alerts, policy)
        return ExpiryAgentResult(alerts=tuple(alerts), label_tasks=tuple(label_tasks))

