import os
from uuid import uuid4

from fastapi.testclient import TestClient

os.environ["SERVICE_TOKEN"] = uuid4().hex
from app.main import app  # noqa: E402

client = TestClient(app)


def test_access():
    headers = {"X-Correlation-Id": str(uuid4())}
    assert client.get("/health/ready").status_code == 200
    assert client.get("/internal/probe", headers=headers).status_code == 401
    headers["Authorization"] = "Bearer " + os.environ["SERVICE_TOKEN"]
    assert (
        client.get("/internal/probe", headers=headers).json()["service"] == "analytics"
    )
    headers["X-Correlation-Id"] = "bad"
    assert client.get("/internal/probe", headers=headers).status_code == 422
