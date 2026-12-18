from app.api.analysis import router
import json
import logging
import os
import secrets
from uuid import UUID

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel

app = FastAPI(
    title="Sentinel internal", docs_url=None, redoc_url=None, openapi_url=None
)
token = os.environ["SERVICE_TOKEN"]
if len(token) < 32:
    raise RuntimeError("Service token too short")


class Probe(BaseModel):
    status: str = "UP"
    service: str = "analytics"


@app.get("/health/live")
@app.get("/health/ready")
def health() -> Probe:
    return Probe()


@app.get("/internal/probe")
def probe(
    x_correlation_id: UUID = Header(), authorization: str = Header(default="")
) -> Probe:
    allowed = secrets.compare_digest(authorization.encode(), f"Bearer {token}".encode())
    logging.getLogger("uvicorn.error").info(
        json.dumps({"correlationId": str(x_correlation_id), "authorized": allowed})
    )
    if not allowed:
        raise HTTPException(status_code=401, detail="Unauthorized")
    return Probe()


app.include_router(router)

if os.environ.get("OTEL_EXPORTER_OTLP_ENDPOINT"):
    from opentelemetry import trace
    from opentelemetry.exporter.otlp.proto.http.trace_exporter import OTLPSpanExporter
    from opentelemetry.instrumentation.fastapi import FastAPIInstrumentor
    from opentelemetry.sdk.resources import Resource
    from opentelemetry.sdk.trace import TracerProvider
    from opentelemetry.sdk.trace.export import BatchSpanProcessor

    provider = TracerProvider(resource=Resource.create({"service.name": "sentinel-ai"}))
    provider.add_span_processor(BatchSpanProcessor(OTLPSpanExporter()))
    trace.set_tracer_provider(provider)
    FastAPIInstrumentor.instrument_app(app)
