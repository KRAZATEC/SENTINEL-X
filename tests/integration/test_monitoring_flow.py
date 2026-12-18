import time
from uuid import uuid4
from pathlib import Path
import sys
import httpx
import pytest
from test_enterprise import client, call, login, credentials

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "sdk/python"))
from sentinelx import SentinelClient


def test_monitoring(client):
    c = client
    login(c, credentials())
    org = call(c, "POST", "/organizations", json={"name": "Synthetic monitoring"})["id"]
    c.headers["X-Organization-Id"] = org
    project = call(
        c, "POST", "/projects", json={"name": "Drift", "environment": "TEST"}
    )["id"]
    model = call(
        c,
        "POST",
        "/models?projectId=" + project,
        json={"name": "Synthetic classifier", "framework": "sklearn"},
    )["id"]
    prefix = "/models/" + model
    version = call(
        c,
        "POST",
        prefix + "/versions",
        json={"version": "v1", "inputSchema": {"amount": "NUMBER", "kind": "STRING"}},
    )["id"]
    path = "/versions/" + version
    samples = [{"amount": i, "kind": "A"} for i in range(60)]
    call(
        c,
        "POST",
        path + "/baselines",
        json={"task": "classification", "samples": samples},
    )
    key = call(c, "POST", path + "/keys")

    def wait(window, revision=1):
        for _ in range(120):
            for row in call(c, "GET", prefix + "/health"):
                if (
                    row["id"] == window
                    and row["revision"] == revision
                    and row["state"] != "PENDING"
                ):
                    return row
            time.sleep(2)
        pytest.fail("No completed result for " + window)

    def assert_rejected(code, rows):
        with pytest.raises(httpx.HTTPStatusError) as err:
            sdk.send(rows)
        assert err.value.response.status_code == code

    with SentinelClient(
        str(c.base_url.copy_with(path="/")), key["api_key"], timeout=40
    ) as sdk:

        def events(shift):
            return [
                sdk.prediction(
                    features={"amount": i + shift, "kind": "A"},
                    prediction={"value": "ok"},
                    latency_ms=i + 1,
                )
                for i in range(60)
            ]

        invalid = events(0)
        invalid[0]["features"]["amount"] = "wrong type"
        assert_rejected(400, invalid)
        healthy = wait(sdk.send(events(0))["window_id"])
        assert (
            healthy["state"] == "HEALTHY"
            and healthy["report"]["metrics"]["quality"] is None
        )
        changed = events(500)
        batch = str(uuid4())
        id = sdk.send(changed, batch_id=batch)["window_id"]
        assert sdk.send(changed, batch_id=batch)["duplicate"]
        result = wait(id)
        assert result["state"] == "DRIFT" and result["incident_id"]
        evidence = call(c, "GET", "/incidents/" + result["incident_id"] + "/evidence")
        assert call(c, "GET", "/" + evidence[0]["source_ref"]) == result["report"]
        call(
            c,
            "PUT",
            path + "/labels/" + changed[0]["event_id"],
            202,
            json={"value": "ok", "source": "seeded-test"},
        )
        assert wait(id, 2)["report"]["metrics"]["quality"]["accuracy"] == 1.0
        assert len(call(c, "GET", "/incidents?projectId=" + project)) == 1
        call(c, "DELETE", path + "/keys/" + key["id"], 204)
        assert_rejected(401, events(0))
