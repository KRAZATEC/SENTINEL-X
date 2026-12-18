import json
import httpx
import pytest
from sentinelx import SentinelClient


def test_retry():
    bodies = []

    def capture(request):
        bodies.append(request.content)
        if len(bodies) == 1:
            return httpx.Response(503)
        return httpx.Response(202, json={"ok": True})

    with SentinelClient(
        "http://localhost:8080",
        "sx_test",
        transport=httpx.MockTransport(capture),
        redact=["private"],
        buffer_size=2,
    ) as c:
        for _ in range(2):
            c.log_prediction(
                features={"private": "sensitive"},
                prediction={"label": "a", "probability": 0.9},
                latency_ms=2,
            )
    assert bodies[0] == bodies[1] and b"sensitive" not in bodies[0]
    assert json.loads(bodies[0])["events"][0]["prediction"] == {
        "value": "a",
        "confidence": 0.9,
    }


def test_transport():
    with pytest.raises(ValueError):
        SentinelClient("http://remote", "sx_test")
