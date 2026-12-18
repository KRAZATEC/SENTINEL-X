import asyncio
import httpx
import pytest
from sentinelx.integrations import Connector, PredictionWrapper, ASGITiming


def test_adapters():
    calls = []

    def mock(req):
        calls.append(req.url.path)
        return httpx.Response(
            200,
            json={
                "ok": True,
                "data": {"result": [1]},
                "html_url": "fixture",
                "ts": "one",
            },
        )

    for kind, target in [
        ("github", "org/repo"),
        ("slack", "testing"),
        ("prometheus", "http://localhost:9090"),
    ]:
        c = Connector(
            kind, target=target, token="test", transport=httpx.MockTransport(mock)
        )
        assert c.check()
        with pytest.raises(PermissionError):
            c.publish("a", "b")
        if kind == "prometheus":
            assert c.query("up") == [1]
        else:
            assert c.publish("a", "b", approved=True)
        c.close()
    assert "/repos/org/repo/issues" in calls and "/api/chat.postMessage" in calls


def test_wrapper_and_asgi():
    events = []

    class Client:
        def log_prediction(self, **kw):
            events.append(kw)

    wrapper = PredictionWrapper(
        lambda x: [4], Client(), lambda x: [{"v": x}], lambda y: [{"value": y[0]}]
    )
    assert wrapper(2) == [4] and events[0]["prediction"]["value"] == 4

    async def app(scope, receive, send):
        await send({"type": "http.response.start", "status": 201})

    async def send(msg):
        pass

    asyncio.run(
        ASGITiming(app, lambda code, t: events.append(code))(
            {"type": "http"}, None, send
        )
    )
    assert events[-1] == 201
