from uuid import uuid4
import os
from fastapi.testclient import TestClient


def test_internal_contract(monkeypatch):
    monkeypatch.setenv("SERVICE_TOKEN", uuid4().hex)
    from app.main import app
    from app.api import analysis
    from app.gateway.router import Gateway

    monkeypatch.setattr(analysis, "gateway", Gateway({}))
    with TestClient(app) as client:
        assert client.get("/v1/providers").status_code == 401
        headers = {"Authorization": "Bearer " + os.environ["SERVICE_TOKEN"]}
        assert client.get("/v1/providers", headers=headers).json() == {
            "mode": "local",
            "providers": [],
        }
        assert (
            client.post(
                "/v1/inference", json={"prompt": "test"}, headers=headers
            ).json()["status"]
            == "DEGRADED"
        )
        event = dict(
            event_id=str(uuid4()),
            request_id="unit",
            event_timestamp="2026-01-01T00:00:00Z",
            features={"x": 17},
            prediction={"value": "ok"},
            latency_ms=7,
        )
        payload = {"baseline": [{"x": i} for i in range(30)], "events": [event]}
        for route in (
            "monitoring/evaluate",
            "anomalies/score",
            "drift/evaluate",
            "explanations/generate",
        ):
            assert (
                client.post("/v1/" + route, headers=headers, json=payload).status_code
                == 200
            )
        assert (
            client.post("/v1/monitoring/evaluate", headers=headers, json={}).status_code
            == 422
        )
