"""Run with scripts/verify-enterprise.ps1 against an isolated database."""

import os
import secrets
from uuid import uuid4

import httpx
import pytest


@pytest.fixture
def client():
    with httpx.Client(
        base_url=os.environ["SENTINEL_TEST_URL"] + "/api/v1",
        timeout=40,
        headers={"X-Sentinel-Request": "1"},
    ) as c:
        yield c


def call(c, method, path, expected=200, **kwargs):
    r = c.request(method, path, **kwargs)
    assert r.status_code == expected, (
        method,
        path,
        r.status_code,
        r.headers.get("x-correlation-id"),
    )
    if expected >= 400:
        assert r.json()["correlation_id"] == r.headers["x-correlation-id"]
    return r.json() if r.content else None


def credentials():
    return {"email": f"{uuid4()}@example.test", "password": secrets.token_urlsafe(24)}


def login(c, cred, route="register"):
    result = call(c, "POST", "/auth/" + route, json=cred)
    c.headers["Authorization"] = "Bearer " + result["accessToken"]
    return call(c, "GET", "/users/me")["id"]


def test_session(client):
    c = client
    cred = credentials()
    call(c, "GET", "/users/me", 401)
    call(
        c, "POST", "/auth/register", 403, headers={"X-Sentinel-Request": "0"}, json=cred
    )
    call(c, "POST", "/auth/register", 400, json={**cred, "password": "tiny"})
    uid = login(c, cred)
    call(c, "POST", "/auth/register", 409, json=cred)
    old = c.cookies["sx_refresh"]
    c.headers.pop("Authorization")
    result = call(c, "POST", "/auth/refresh")
    assert old != c.cookies["sx_refresh"]
    c.headers["Authorization"] = "Bearer " + result["accessToken"]
    assert call(c, "GET", "/users/me")["id"] == uid
    call(c, "POST", "/auth/refresh", 401, headers={"Cookie": "sx_refresh=" + old})
    call(c, "GET", "/users/me", 401)
    c.headers.pop("Authorization")
    call(c, "POST", "/auth/refresh", 401)
    call(
        c,
        "POST",
        "/auth/login",
        401,
        json={**cred, "password": secrets.token_urlsafe(24)},
    )
    assert login(c, cred, "login") == uid
    call(c, "POST", "/auth/logout", 204)
    call(c, "GET", "/users/me", 401)
    assert "sx_refresh" not in c.cookies


def test_lockout(client):
    cred = credentials()
    login(client, cred)
    for _ in range(5):
        call(
            client,
            "POST",
            "/auth/login",
            401,
            json={**cred, "password": secrets.token_urlsafe(24)},
        )
    call(client, "POST", "/auth/login", 429, json=cred)


def test_tenants(client):
    c = client
    admin = login(c, credentials())
    org = call(c, "POST", "/organizations", json={"name": "North"})["id"]
    c.headers["X-Organization-Id"] = org
    project = {"name": "Risk", "environment": "TEST"}
    key = {"Idempotency-Key": str(uuid4())}
    pid = call(c, "POST", "/projects", json=project, headers=key)["id"]
    assert call(c, "POST", "/projects", json=project, headers=key)["id"] == pid
    call(c, "POST", "/projects", 409, json={**project, "name": "Other"}, headers=key)
    call(c, "GET", "/projects?size=500", 400)
    call(c, "PATCH", f"/projects/{pid}", json={**project, "name": "Risk 2"})
    assert call(c, "GET", "/projects")[0]["name"] == "Risk 2"
    call(c, "PATCH", "/users/" + admin, 403, json={"role": "AUDITOR"})
    models = "/models?projectId=" + pid
    incidents = "/incidents?projectId=" + pid
    payload = {"name": "Classifier", "framework": "scikit-learn"}
    member = credentials()
    with httpx.Client(
        base_url=c.base_url, headers={"X-Sentinel-Request": "1"}, timeout=40
    ) as other:
        uid = login(other, member)
        foreign = call(other, "POST", "/organizations", json={"name": "South"})["id"]
        other.headers["X-Organization-Id"] = foreign
        call(other, "GET", "/projects/" + pid, 404)
        other.headers["X-Organization-Id"] = org
        call(other, "GET", "/organizations/" + org, 404)
        call(other, "GET", "/projects", 404)
        call(other, "GET", "/audit-logs", 404)
        call(
            c,
            "POST",
            "/users",
            204,
            json={"email": member["email"], "role": "ML_ENGINEER"},
        )
        assert call(other, "GET", "/projects") == []
        call(other, "GET", "/projects/" + pid, 404)
        call(other, "POST", "/projects", 403, json=project)
        grant = f"/projects/{pid}/members/{uid}"
        call(c, "PUT", grant, 204)
        model = call(other, "POST", models, json=payload)["id"]
        versions = "/models/" + model + "/versions"
        v = {"version": "1.0", "inputSchema": {"amount": "NUMBER"}}
        call(other, "POST", versions, json=v)
        call(other, "POST", versions, 409, json=v)
        assert call(other, "GET", versions)[0]["input_schema"] == v["inputSchema"]
        call(other, "GET", "/users", 403)
        call(other, "GET", "/audit-logs", 403)
        incident = {"title": "Latency increase", "severity": "HIGH"}
        call(other, "POST", incidents, 403, json=incident)
        call(c, "PATCH", "/users/" + uid, 204, json={"role": "SECURITY_ANALYST"})
        call(other, "POST", models, 403, json=payload)
        path = "/incidents/" + call(other, "POST", incidents, json=incident)["id"]
        call(other, "PATCH", path, 409, json={"status": "CLOSED"})
        for status in ("INVESTIGATING", "RESOLVED", "CLOSED"):
            assert (
                call(other, "PATCH", path, json={"status": status, "ownerId": uid})[
                    "status"
                ]
                == status
            )
        assert call(other, "GET", path + "/evidence") == []
        call(c, "DELETE", grant, 204)
        call(other, "GET", versions, 404)
        call(other, "GET", path, 404)
        call(c, "DELETE", "/users/" + uid, 204)
        call(other, "GET", "/projects", 404)
    events = call(c, "GET", "/audit-logs")
    assert all(e["organization_id"] == org for e in events)
    assert sum(e["action"] == "PROJECT_CREATED" for e in events) == 1
    assert any(e["action"] == "INCIDENT_CLOSED" for e in events)
    assert member["password"] not in str(events)
