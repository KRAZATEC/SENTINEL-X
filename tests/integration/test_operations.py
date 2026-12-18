import time
from uuid import uuid4
import httpx
from test_enterprise import client, call, login, credentials


def test_operations(client):
    c = client
    login(c, credentials())
    org = call(c, "POST", "/organizations", json={"name": "Security lab"})["id"]
    c.headers["X-Organization-Id"] = org
    pid = call(c, "POST", "/projects", json={"name": "Cases", "environment": "TEST"})[
        "id"
    ]
    suffix = "?projectId=" + pid

    def send(path, data):
        return call(
            c, "POST", path, json=data, headers={"Idempotency-Key": str(uuid4())}
        )

    indicator = dict(
        kind="DOMAIN",
        indicator="fixture.example",
        source="synthetic",
        confidence=95,
        expiresAt="2000-01-01T00:00:00Z",
    )
    send("/indicators" + suffix, indicator)
    signal = dict(
        kind="DOMAIN",
        indicator=indicator["indicator"],
        source="sandbox",
        detail="fixture",
    )
    assert send("/telemetry/events" + suffix, signal)["incident_id"] is None
    indicator["expiresAt"] = "2099-01-01T00:00:00Z"
    send("/indicators" + suffix, indicator)
    incident = send("/telemetry/events" + suffix, signal)["incident_id"]
    assert incident
    public = send(
        "/documents" + suffix,
        dict(
            title="Indicator match", content="Confirm indicator match", personal=False
        ),
    )
    send(
        "/documents" + suffix,
        dict(title="Indicator match", content="Private indicator match", personal=True),
    )
    start = "/incidents/" + incident + "/investigations"
    job = send(start, {"objective": "Confirm indicator match"})["id"]
    path = "/investigations/" + job
    for _ in range(90):
        check = call(c, "GET", path)
        if check["status"] == "COMPLETED":
            break
        time.sleep(2)
    assert check["status"] == "COMPLETED"
    report = call(c, "GET", path + "/report")
    assert [d["id"] for d in report["documents"]] == [public["id"]]
    assert (
        report["findings"][0]["evidence_ids"]
        == call(c, "GET", "/incidents/" + incident)["evidence_ids"]
    )
    assert len(call(c, "GET", path + "/steps")) == 4
    call(c, "POST", path + "/cancel", 409)
    proposal = {
        "incidentId": incident,
        "actionType": "MODEL_ROLLBACK_SIMULATION",
        "reason": "test only",
    }
    action = "/response/actions/" + send("/response/actions", proposal)["id"]
    assert call(c, "POST", action + "/dry-run")["eligible"]
    call(c, "POST", action + "/approve", 403)
    with httpx.Client(
        base_url=c.base_url,
        headers={"X-Sentinel-Request": "1", "X-Organization-Id": org},
        timeout=60,
    ) as other:
        cred = credentials()
        uid = login(other, cred)
        call(other, "GET", path, 404)
        call(
            c,
            "POST",
            "/users",
            204,
            json={"email": cred["email"], "role": "INCIDENT_RESPONDER"},
        )
        call(c, "PUT", f"/projects/{pid}/members/{uid}", 204)
        call(other, "POST", action + "/execute", 409)
        call(other, "POST", action + "/approve")
        call(
            c,
            "PUT",
            "/ai/policy",
            json={"responsesEnabled": False, "localSummary": False},
        )
        call(other, "POST", action + "/execute", 409)
        call(
            c,
            "PUT",
            "/ai/policy",
            json={"responsesEnabled": True, "localSummary": False},
        )
        for _ in range(2):
            assert call(other, "POST", action + "/execute")["status"] == "VERIFIED"
        assert (
            sum(e["action"] == "ACTION_VERIFIED" for e in call(c, "GET", "/audit-logs"))
            == 1
        )
        reject = "/response/actions/" + send("/response/actions", proposal)["id"]
        assert call(other, "POST", reject + "/reject")["status"] == "REJECTED"
        call(other, "POST", reject + "/execute", 409)
