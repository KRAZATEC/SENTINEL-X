"""Opt-in adapters. Callers own outbound authorization and redaction."""

import time
import re
import httpx


class PredictionWrapper:
    """Wrap sklearn.predict, a tensor callable or a model-serving function."""

    def __init__(self, predict, client, encode, decode):
        self.predict = predict
        self.client = client
        self.encode = encode
        self.decode = decode

    def __call__(self, inputs):
        start = time.perf_counter()
        result = self.predict(inputs)
        elapsed = (time.perf_counter() - start) * 1000
        for features, prediction in zip(
            self.encode(inputs), self.decode(result), strict=True
        ):
            self.client.log_prediction(
                features=features, prediction=prediction, latency_ms=elapsed
            )
        return result


class ASGITiming:
    def __init__(self, app, observe):
        self.app = app
        self.observe = observe

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.app(scope, receive, send)
        start = time.perf_counter()
        status = 500

        async def capture(message):
            nonlocal status
            if message["type"] == "http.response.start":
                status = message["status"]
            await send(message)

        try:
            return await self.app(scope, receive, capture)
        finally:
            self.observe(status, (time.perf_counter() - start) * 1000)


def instrument_flask(app, observe):
    from flask import g

    @app.before_request
    def sentinel_begin():
        g.sentinel_start = time.perf_counter()

    @app.after_request
    def sentinel_end(response):
        if hasattr(g, "sentinel_start"):
            observe(
                response.status_code, (time.perf_counter() - g.sentinel_start) * 1000
            )
        return response


class Connector:
    """Explicit connection tests. Outbound writes are never automatic."""

    def __init__(self, kind, *, token="", target="", transport=None):
        if kind not in {"github", "slack", "prometheus"}:
            raise ValueError("Unknown connector")
        if kind == "github" and not re.fullmatch(r"[\w.-]+/[\w.-]+", target):
            raise ValueError("Expected owner/repo")
        if kind == "prometheus" and not re.fullmatch(
            r"https://[\w.-]+(:\d+)?|http://(127\.0\.0\.1|localhost|prometheus):\d+",
            target,
        ):
            raise ValueError("Select a trusted Prometheus server")
        if kind != "prometheus" and not token:
            raise ValueError("Token required")
        self.kind = kind
        self.target = target
        url = {
            "github": "https://api.github.com/repos/" + target + "/",
            "slack": "https://slack.com/api/",
            "prometheus": target + "/",
        }[kind]
        self.http = httpx.Client(
            base_url=url,
            timeout=8,
            trust_env=False,
            transport=transport,
            headers={"Authorization": "Bearer " + token} if token else {},
        )

    def check(self):
        if self.kind == "slack":
            return (
                self.http.post("auth.test").raise_for_status().json().get("ok") is True
            )
        return self.http.get("-/ready" if self.kind == "prometheus" else "").is_success

    def query(self, expression):
        if self.kind != "prometheus":
            raise ValueError("Prometheus only")
        return (
            self.http.get("api/v1/query", params={"query": expression})
            .raise_for_status()
            .json()["data"]["result"]
        )

    def publish(self, title, text, *, approved=False):
        if not approved:
            raise PermissionError("Explicit approval required")
        if self.kind == "github":
            return (
                self.http.post("issues", json={"title": title, "body": text})
                .raise_for_status()
                .json()["html_url"]
            )
        if self.kind == "slack":
            r = (
                self.http.post(
                    "chat.postMessage",
                    json={"channel": self.target, "text": title + "\n" + text},
                )
                .raise_for_status()
                .json()
            )
            if not r.get("ok"):
                raise RuntimeError("Message rejected")
            return r["ts"]
        raise ValueError("Read-only connector")

    def close(self):
        self.http.close()
