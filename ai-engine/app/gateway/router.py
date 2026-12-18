"""Environment policy is a hard ceiling. Only explicitly public prompts may leave the host."""

import asyncio
import logging
import os
import re
import json
import time
from dataclasses import dataclass
from typing import Literal
from urllib.parse import urlsplit
import httpx
from pydantic import BaseModel, ConfigDict, Field


class Request(BaseModel):
    model_config = ConfigDict(extra="forbid")
    prompt: str = Field(min_length=1, max_length=16000)
    classification: Literal["public", "internal", "restricted"] = "restricted"
    allow_cloud: bool = False
    max_tokens: int = Field(default=256, ge=1, le=2048)
    json_output: bool = False


@dataclass(frozen=True)
class Provider:
    name: str
    local: bool
    endpoint: str
    model: str
    secret: str
    structured: bool = False

    def headers(self):
        return {"Authorization": "Bearer " + self.secret} if self.secret else {}

    async def check(self, client):
        ollama = self.name == "ollama"
        try:
            r = await client.get(
                self.endpoint + ("/api/tags" if ollama else "/models"),
                headers=self.headers(),
            )
            r.raise_for_status()
            data = r.json()
            return any(
                item.get("name" if ollama else "id") == self.model
                for item in data["models" if ollama else "data"]
            )
        except (httpx.HTTPError, ValueError, TypeError, KeyError, AttributeError):
            return False

    async def generate(self, client, request):
        prompt = request.prompt
        if not self.local:
            prompt = re.sub(
                r"(?i)\b(?:bearer\s+|(?:api[_-]?key|password|token)\s*[:=]\s*)\S+|[\w.+-]+@[\w.-]+|\bsx_[0-9a-f]+",
                "[redacted]",
                prompt,
            )
        body = {
            "model": self.model,
            "messages": [{"role": "user", "content": prompt}],
            "stream": False,
        }
        ollama = self.name == "ollama"
        if ollama:
            body["options"] = {"temperature": 0.1, "num_predict": request.max_tokens}
            if request.json_output:
                body["format"] = "json"
        else:
            body.update(temperature=0.1, max_tokens=request.max_tokens)
            if request.json_output:
                body["response_format"] = {"type": "json_object"}
        r = await client.post(
            self.endpoint + ("/api/chat" if ollama else "/chat/completions"),
            json=body,
            headers=self.headers(),
        )
        r.raise_for_status()
        data = r.json()
        if ollama:
            content = data["message"]["content"]
            usage = {
                "prompt_tokens": data.get("prompt_eval_count"),
                "completion_tokens": data.get("eval_count"),
            }
            finish = data.get("done_reason")
        else:
            choice = data["choices"][0]
            content = choice["message"]["content"]
            usage = data.get("usage")
            finish = choice.get("finish_reason")
        if not isinstance(content, str) or not content.strip():
            raise ValueError()
        if request.json_output and not isinstance(json.loads(content), dict):
            raise ValueError()
        return dict(
            content=content,
            provider=self.name,
            model=self.model,
            usage=usage,
            finish_reason=finish,
        )


class Gateway:
    def __init__(self, env=None):
        env = os.environ if env is None else env
        self.mode = env.get("AI_MODE", "local")
        if self.mode not in {"local", "hybrid", "cloud"}:
            raise ValueError("Invalid AI_MODE")
        self.cloud = env.get("AI_ALLOW_CLOUD") == "true"
        self.fallback = env.get("AI_CLOUD_FALLBACK") == "true"
        self.first = env.get("AI_CLOUD_FIRST") == "true"
        self.providers = []
        for name, default, local in [
            ("ollama", "http://ollama:11434", True),
            ("llamacpp", "http://llamacpp:8080/v1", True),
            ("groq", "https://api.groq.com/openai/v1", False),
            ("openai", "https://api.openai.com/v1", False),
        ]:
            prefix = name.upper()
            model = env.get(prefix + "_MODEL")
            secret = env.get(prefix + "_API_KEY", "")
            if not model or (not local and not secret):
                continue
            endpoint = env.get(prefix + "_URL", default).rstrip("/")
            url = urlsplit(endpoint)
            if (
                url.scheme not in ("http", "https")
                or not url.hostname
                or url.username
                or url.password
                or url.query
                or url.fragment
                or (
                    local
                    and url.hostname
                    not in {
                        "localhost",
                        "127.0.0.1",
                        "ollama",
                        "llamacpp",
                        "host.docker.internal",
                        "::1",
                    }
                )
                or (not local and url.scheme != "https")
            ):
                raise ValueError("Invalid configured provider endpoint")
            self.providers.append(
                Provider(
                    name,
                    local,
                    endpoint,
                    model,
                    secret,
                    env.get(prefix + "_JSON") == "true",
                )
            )
        self.providers.sort(key=lambda p: p.local == self.first)

    def enabled(self, p):
        if p.local:
            return self.mode != "cloud"
        return (
            self.mode != "local"
            and self.cloud
            and (self.mode == "cloud" or self.first or self.fallback)
        )

    async def route(self, request, client):
        started = time.monotonic()
        attempts = []
        for p in self.providers:
            if not self.enabled(p) or (request.json_output and not p.structured):
                continue
            if not p.local and (
                not request.allow_cloud or request.classification != "public"
            ):
                continue
            if not p.local and attempts and self.mode == "hybrid" and not self.fallback:
                continue
            for retry in range(2):
                attempts.append(p.name)
                try:
                    result = await p.generate(client, request)
                    latency = round(1000 * (time.monotonic() - started))
                    logging.getLogger("uvicorn.error").info(
                        json.dumps(
                            dict(
                                provider=p.name,
                                mode=self.mode,
                                latency_ms=latency,
                                attempts=attempts,
                            )
                        )
                    )
                    return dict(
                        status="OK", latency_ms=latency, attempts=attempts, **result
                    )
                except httpx.HTTPStatusError as e:
                    if e.response.status_code not in (429, 500, 502, 503, 504):
                        break
                except httpx.TransportError:
                    pass
                except (ValueError, KeyError, TypeError, IndexError, AttributeError):
                    break
                if retry == 0:
                    await asyncio.sleep(0.1)
        return dict(
            status="DEGRADED",
            reason="no_eligible_provider" if not attempts else "providers_unavailable",
            attempts=attempts,
        )
