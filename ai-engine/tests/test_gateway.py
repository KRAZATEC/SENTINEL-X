import asyncio
import json
import httpx
from app.gateway.router import Gateway, Request


def run(policy, request, handler):
    async def test():
        async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as client:
            return await Gateway(policy).route(request, client)

    return asyncio.run(test())


def test_local_and_cloud():
    def local(req):
        assert req.url.host == "ollama"
        return httpx.Response(
            200, json={"message": {"content": "local"}, "eval_count": 3}
        )

    env = {
        "OLLAMA_MODEL": "test",
        "GROQ_MODEL": "test",
        "GROQ_API_KEY": "test",
        "AI_ALLOW_CLOUD": "true",
    }
    assert run(env, Request(prompt="local"), local)["usage"]["completion_tokens"] == 3

    def compatible(req):
        return httpx.Response(
            200,
            json={"choices": [{"message": {"content": "ok"}, "finish_reason": "stop"}]},
        )

    for name in ("LLAMACPP", "OPENAI", "GROQ"):
        config = {
            name + "_MODEL": "test",
            name + "_API_KEY": "test",
            "AI_ALLOW_CLOUD": "true",
            "AI_MODE": "local" if name == "LLAMACPP" else "cloud",
        }
        assert (
            run(
                config,
                Request(prompt="ok", classification="public", allow_cloud=True),
                compatible,
            )["provider"]
            == name.lower()
        )


def test_policy():
    calls = []
    env = {
        "OLLAMA_MODEL": "test",
        "GROQ_MODEL": "test",
        "GROQ_API_KEY": "test",
        "AI_ALLOW_CLOUD": "true",
        "AI_CLOUD_FALLBACK": "true",
    }

    def provider(req):
        calls.append(req.url.host)
        if req.url.host == "ollama":
            raise httpx.ReadTimeout("slow")
        assert (
            "private@example.test"
            not in json.loads(req.content)["messages"][0]["content"]
        )
        return httpx.Response(200, json={"choices": [{"message": {"content": "ok"}}]})

    public = Request(
        prompt="private@example.test", classification="public", allow_cloud=True
    )
    assert run(env, public, provider)["status"] == "DEGRADED"
    env["AI_MODE"] = "hybrid"
    assert (
        run(env, Request(prompt="restricted", allow_cloud=True), provider)["status"]
        == "DEGRADED"
    )
    assert calls == ["ollama"] * 4
    assert run(env, public, provider)["provider"] == "groq"
    env["AI_CLOUD_FIRST"] = "true"
    assert run(env, public, provider)["attempts"] == ["groq"]
    assert run({}, public, provider)["status"] == "DEGRADED"
