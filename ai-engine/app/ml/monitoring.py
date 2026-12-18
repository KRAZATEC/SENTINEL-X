"""Deterministic window evaluation. No provider calls or external downloads."""

from collections import Counter
from datetime import datetime
from typing import Annotated, Literal
from uuid import UUID

import numpy as np
import pandas as pd
from pydantic import BaseModel, ConfigDict, Field, FiniteFloat, model_validator
from scipy.spatial.distance import jensenshannon
from scipy.stats import ks_2samp, wasserstein_distance
from sklearn.ensemble import IsolationForest
from sklearn.metrics import (
    accuracy_score,
    confusion_matrix,
    precision_recall_fscore_support,
    mean_absolute_error,
    mean_squared_error,
)

Scalar = bool | Annotated[str, Field(max_length=256)] | FiniteFloat
Features = Annotated[dict[str, Scalar | None], Field(min_length=1, max_length=128)]
MINIMUM = 30


class Data(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)


class Prediction(Data):
    value: Scalar
    probabilities: dict[str, FiniteFloat] | None = None
    confidence: FiniteFloat | None = Field(default=None, ge=0, le=1)

    @model_validator(mode="after")
    def check(self):
        p = self.probabilities
        if p is not None and (
            not 1 <= len(p) <= 100
            or any(not 0 <= v <= 1 for v in p.values())
            or abs(sum(p.values()) - 1) > 1e-6
        ):
            raise ValueError("Invalid class probabilities")
        return self


class Observation(Data):
    event_id: str
    event_timestamp: str
    features: Features
    prediction: Prediction
    latency_ms: FiniteFloat = Field(ge=0, le=86400000)
    status: Literal["SUCCESS", "ERROR"] = "SUCCESS"
    ground_truth: Scalar | None = None
    request_id: str = Field(min_length=1, max_length=128)
    label_source: str | None = None

    @model_validator(mode="after")
    def check(self):
        UUID(self.event_id)
        if datetime.fromisoformat(self.event_timestamp).tzinfo is None:
            raise ValueError("UTC offset required")
        return self


class Window(Data):
    baseline: list[Features] = Field(min_length=MINIMUM, max_length=1000)
    events: list[Observation] = Field(min_length=1, max_length=512)
    task: Literal["classification", "regression"] = "classification"

    @model_validator(mode="after")
    def validate_window(self):
        fields = self.baseline[0].keys()
        if len({r.event_id for r in self.events}) != len(self.events):
            raise ValueError("Duplicate event")
        kinds = {}
        for row in self.baseline + [e.features for e in self.events]:
            if row.keys() != fields:
                raise ValueError("Schema mismatch")
            for name, v in row.items():
                if v is None:
                    continue
                if isinstance(v, float) and abs(v) > 1e30:
                    raise ValueError("Out of range")
                if kinds.setdefault(name, type(v)) is not type(v):
                    raise ValueError("Feature type mismatch")
        if self.task == "regression":
            for e in self.events:
                for x in [e.prediction.value, e.ground_truth]:
                    if x is not None and (type(x) is not float or abs(x) > 1e30):
                        raise ValueError("Numeric targets required")
        return self


def distribution(a, b):
    # Positive smoothing keeps empty reference bins finite.
    x = (a + 0.5) / (a.sum() + 0.5 * len(a))
    y = (b + 0.5) / (b.sum() + 0.5 * len(b))
    return {
        "psi": float(((y - x) * np.log(y / x)).sum()),
        "js_divergence": float(jensenshannon(x, y, base=2) ** 2),
    }


def drift(reference, current):
    results = []
    for name in reference.columns:
        a, b = reference[name], current[name]
        delta = float(b.isna().mean() - a.isna().mean())
        x, y = a.dropna(), b.dropna()
        result = dict(
            feature=name,
            reference_count=len(x),
            current_count=len(y),
            missing_delta=delta,
            reasons=[],
        )
        if min(len(a), len(b)) >= MINIMUM and abs(delta) >= 0.15:
            result["reasons"].append(
                "missing rate changed by at least 15 percentage points"
            )
        if min(len(x), len(y)) < MINIMUM:
            result["warning"] = "insufficient non-missing observations"
        elif pd.api.types.is_numeric_dtype(x) and not pd.api.types.is_bool_dtype(x):
            cuts = np.unique(np.quantile(x, np.arange(1, 10) / 10))
            bins = np.r_[-np.inf, cuts, np.inf]
            result.update(
                distribution(np.histogram(x, bins)[0], np.histogram(y, bins)[0])
            )
            test = ks_2samp(x, y, method="asymp")
            result.update(
                ks=float(test.statistic),
                p_value=float(test.pvalue),
                wasserstein=float(wasserstein_distance(x, y)),
            )
            if test.statistic >= 0.25 and test.pvalue < 0.01 / len(reference.columns):
                result["reasons"].append(
                    "KS ≥ 0.25 with adjusted significance below 0.01"
                )
        else:
            keys = list(set(x) | set(y))
            result.update(
                distribution(
                    x.value_counts().reindex(keys, fill_value=0).to_numpy(),
                    y.value_counts().reindex(keys, fill_value=0).to_numpy(),
                )
            )
            if result["js_divergence"] >= 0.10:
                result["reasons"].append("categorical JS divergence ≥ 0.10 bits")
        result["drifted"] = bool(result["reasons"])
        results.append(result)
    return results


def label(x):
    if type(x) is float and x.is_integer():
        return str(int(x))
    return str(x).lower() if isinstance(x, bool) else str(x)


def performance(window):
    events = window.events
    ok = [e for e in events if e.status == "SUCCESS"]
    labelled = [e for e in ok if e.ground_truth is not None]
    times = [datetime.fromisoformat(e.event_timestamp) for e in events]
    span = (max(times) - min(times)).total_seconds()
    metrics = dict(
        count=len(events),
        label_count=len(labelled),
        quality=None,
        error_rate=1 - len(ok) / len(events),
        start=min(times).isoformat(),
        end=max(times).isoformat(),
        events_per_second=(len(events) - 1) / span if span else None,
        latency_ms=dict(
            zip(
                ["p50", "p95", "p99"],
                np.percentile([e.latency_ms for e in events], [50, 95, 99]).tolist(),
            )
        ),
    )
    if window.task == "classification":
        metrics["predictions"] = dict(
            Counter(label(e.prediction.value) for e in ok).most_common(50)
        )
        scores = [
            max(e.prediction.probabilities.values())
            if e.prediction.probabilities
            else e.prediction.confidence
            for e in ok
        ]
        scores = [s for s in scores if s is not None]
        metrics["mean_confidence"] = float(np.mean(scores)) if scores else None
    if not labelled:
        return metrics
    truth = [e.ground_truth for e in labelled]
    pred = [e.prediction.value for e in labelled]
    if window.task == "regression":
        metrics["quality"] = dict(
            mae=float(mean_absolute_error(truth, pred)),
            rmse=float(np.sqrt(mean_squared_error(truth, pred))),
        )
        return metrics
    truth, pred = list(map(label, truth)), list(map(label, pred))
    classes = sorted(set(truth + pred))
    precision, recall, f1, _ = precision_recall_fscore_support(
        truth, pred, average="macro", zero_division=0
    )
    quality = dict(
        accuracy=float(accuracy_score(truth, pred)),
        macro_precision=float(precision),
        macro_recall=float(recall),
        macro_f1=float(f1),
    )
    if len(classes) <= 50:
        quality.update(
            classes=classes,
            confusion_matrix=[[len(truth)]]
            if len(classes) == 1
            else confusion_matrix(truth, pred, labels=classes).tolist(),
        )
    calibrated = [
        (e.prediction.probabilities, label(e.ground_truth))
        for e in labelled
        if e.prediction.probabilities
    ]
    if calibrated:
        brier = []
        buckets = [[] for _ in range(10)]
        for probs, target in calibrated:
            top = max(probs, key=probs.get)
            brier.append(
                sum(
                    (probs.get(k, 0) - int(k == target)) ** 2
                    for k in set(probs) | {target}
                )
            )
            buckets[min(9, int(probs[top] * 10))].append(
                probs[top] - int(top == target)
            )
        quality.update(
            calibration_count=len(calibrated),
            brier_multiclass=float(np.mean(brier)),
            ece=sum(abs(sum(bucket)) for bucket in buckets) / len(calibrated),
        )
    metrics["quality"] = quality
    return metrics


def anomalies(a, b, events):
    columns = [k for k in a.select_dtypes(include="number") if a[k].count() >= MINIMUM]
    if not columns:
        return dict(status="NO_NUMERIC_BASELINE", count=0, examples=[])
    center = a[columns].median()
    train = a[columns].fillna(center)
    sample = b[columns].astype(float).fillna(center)
    model = IsolationForest(
        n_estimators=64, random_state=42, n_jobs=1, contamination=0.05
    )
    model.fit(train)
    scores = -model.score_samples(sample)
    threshold = float(-model.offset_)
    flagged = np.flatnonzero(scores > threshold)
    # Distance from the reference median is supporting context, not a SHAP value.
    distance = (sample - center).abs() / ((train - center).abs().median().replace(0, 1))
    examples = []
    for i in sorted(flagged, key=lambda i: -scores[i])[:10]:
        examples.append(
            dict(
                event_id=events[i].event_id,
                score=float(scores[i]),
                largest_median_deviation=str(distance.iloc[i].idxmax()),
            )
        )
    return dict(
        status="SCORED",
        detector="IsolationForest",
        trees=64,
        seed=42,
        count=len(flagged),
        threshold=threshold,
        examples=examples,
    )


def evaluate(window: Window):
    a = pd.DataFrame(window.baseline)
    b = pd.DataFrame([e.features for e in window.events])
    changes = drift(a, b)
    state = (
        "DRIFT"
        if any(r["drifted"] for r in changes)
        else "INSUFFICIENT_DATA"
        if any("warning" in r for r in changes)
        else "HEALTHY"
    )
    return dict(
        state=state,
        detector_version="distribution-v1",
        policy_version="1",
        minimum_samples=MINIMUM,
        reference_size=len(a),
        metrics=performance(window),
        drift=changes,
        anomalies=anomalies(a, b, window.events),
    )
