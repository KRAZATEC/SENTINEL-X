"""Reproducible synthetic smoke benchmark, never operational data."""

import json
from time import perf_counter
from pathlib import Path
import numpy as np
from sklearn.ensemble import IsolationForest
from sklearn.neighbors import LocalOutlierFactor
from sklearn.metrics import (
    average_precision_score,
    precision_recall_fscore_support,
    confusion_matrix,
)
from sklearn.preprocessing import StandardScaler


def run():
    rng = np.random.default_rng(42)
    train = rng.normal(size=(1000, 4))
    clean = rng.normal(size=(500, 4))
    anomalous = rng.normal(loc=2.5, size=(50, 4))
    x = np.vstack([clean, anomalous])
    y = np.r_[np.zeros(len(clean)), np.ones(len(anomalous))]
    scale = StandardScaler().fit(train)
    reports = []
    for name, model in [
        (
            "IsolationForest",
            IsolationForest(
                n_estimators=64, random_state=42, contamination=0.05, n_jobs=1
            ),
        ),
        (
            "LocalOutlierFactor",
            LocalOutlierFactor(
                novelty=True, n_neighbors=20, contamination=0.05, n_jobs=1
            ),
        ),
    ]:
        model.fit(scale.transform(train))
        start = perf_counter()
        scores = -model.score_samples(scale.transform(x))
        elapsed = perf_counter() - start
        predicted = scores > -model.offset_
        tn, fp, fn, tp = confusion_matrix(y, predicted).ravel()
        p, r, f, _ = precision_recall_fscore_support(
            y, predicted, average="binary", zero_division=0
        )
        reports.append(
            dict(
                detector=name,
                threshold=float(-model.offset_),
                precision=float(p),
                recall=float(r),
                f1=float(f),
                false_positive_rate=float(fp / (tn + fp)),
                average_precision=float(average_precision_score(y, scores)),
                rows_per_second=len(x) / elapsed,
            )
        )
    return dict(
        synthetic=True,
        seed=42,
        training_rows=len(train),
        clean=len(clean),
        anomalies=len(anomalous),
        results=reports,
    )


if __name__ == "__main__":
    output = Path(__file__).resolve().parents[2] / "docs/research/detectors.json"
    output.parent.mkdir(exist_ok=True)
    output.write_text(json.dumps(run(), indent=2) + "\n")
    print(output.read_text())
