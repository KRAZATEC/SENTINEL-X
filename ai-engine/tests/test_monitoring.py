from uuid import uuid4
import pytest
from app.ml.monitoring import Window, evaluate
from pydantic import ValidationError


def window(shift=0, n=60):
    return dict(
        baseline=[{"v": i, "kind": "A"} for i in range(60)],
        events=[
            dict(
                event_id=str(uuid4()),
                event_timestamp=f"2026-01-01T00:00:{i:02}Z",
                request_id=str(i),
                features={"v": i + shift, "kind": "A"},
                prediction={"value": "ok", "probabilities": {"ok": 0.9, "bad": 0.1}},
                latency_ms=i,
            )
            for i in range(n)
        ],
    )


def test_windows():
    result = evaluate(Window(**window()))
    assert result["state"] == "HEALTHY"
    assert result["metrics"]["quality"] is None
    assert result["metrics"]["latency_ms"]["p50"] == 29.5
    assert evaluate(Window(**window(n=1)))["state"] == "INSUFFICIENT_DATA"
    shifted = window(500)
    r = evaluate(Window(**shifted))
    assert r["state"] == "DRIFT"
    assert r["drift"][0]["wasserstein"] == 500
    assert r["anomalies"]["count"] > 0
    assert r == evaluate(Window(**shifted))


def test_labels():
    w = window()
    w["events"][0]["ground_truth"] = "ok"
    w["events"][1]["ground_truth"] = "bad"
    q = evaluate(Window(**w))["metrics"]["quality"]
    assert q["accuracy"] == 0.5 and q["ece"] == pytest.approx(0.4)
    for e in w["events"]:
        e.update(ground_truth=5, prediction={"value": 3})
    assert evaluate(Window(**w, task="regression"))["metrics"]["quality"]["mae"] == 2


def test_categories_and_missingness():
    w = window()
    for e in w["events"]:
        e["features"] = {"v": None, "kind": "B"}
    assert all(r["drifted"] for r in evaluate(Window(**w))["drift"])
    w["events"][0]["features"]["extra"] = 1
    with pytest.raises(ValidationError):
        Window(**w)
