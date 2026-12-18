from app.ml.embedding import embed
from app.ml.explain import Supervised, explain
from pydantic import BaseModel, Field
import asyncio
import os
import secrets
from typing import Annotated
import httpx
from fastapi import APIRouter, Depends, Header, HTTPException
from app.gateway.router import Gateway, Request
from app.ml.monitoring import Window, evaluate


def authorize(authorization: Annotated[str, Header()] = ""):
    if not secrets.compare_digest(
        authorization.encode(), ("Bearer " + os.environ["SERVICE_TOKEN"]).encode()
    ):
        raise HTTPException(401, "Unauthorized")


router = APIRouter(prefix="/v1", dependencies=[Depends(authorize)])
gateway = Gateway()


@router.post("/monitoring/evaluate")
def monitoring(window: Window):
    return evaluate(window)


@router.post("/drift/evaluate")
def drift(window: Window):
    return evaluate(window)["drift"]


@router.post("/anomalies/score")
def anomalies(window: Window):
    return evaluate(window)["anomalies"]


@router.post("/explanations/generate")
def explanations(window: Window):
    report = evaluate(window)
    return dict(
        state=report["state"],
        policy=report["policy_version"],
        explanations=report["drift"],
        anomaly_evidence=report["anomalies"]["examples"],
        quality_basis="labels" if report["metrics"]["quality"] else "unavailable",
    )


@router.get("/providers")
def providers():
    return dict(
        mode=gateway.mode,
        providers=[
            dict(
                name=p.name,
                local=p.local,
                model=p.model,
                eligible=gateway.enabled(p),
                structured=p.structured,
            )
            for p in gateway.providers
        ],
    )


@router.post("/providers/health-check")
async def check():
    async with httpx.AsyncClient(timeout=3, trust_env=False) as client:
        return {
            p.name: await p.check(client)
            for p in gateway.providers
            if gateway.enabled(p)
        }


@router.post("/inference")
async def inference(request: Request):
    # Cold CPU-only models can require over a minute to load.
    local = gateway.mode == "local" or (
        gateway.mode == "hybrid"
        and (not request.allow_cloud or request.classification != "public")
    )
    try:
        async with (
            asyncio.timeout(130 if local else 60),
            httpx.AsyncClient(timeout=120 if local else 12, trust_env=False) as client,
        ):
            return await gateway.route(request, client)
    except TimeoutError:
        return dict(status="DEGRADED", reason="deadline_exceeded")


class Embedding(BaseModel):
    text: str = Field(min_length=1, max_length=4200)


@router.post("/embeddings")
def embedding(payload: Embedding):
    return embed(payload.text)


@router.post("/explanations/shap")
def attribution(sample: Supervised):
    return explain(sample)
