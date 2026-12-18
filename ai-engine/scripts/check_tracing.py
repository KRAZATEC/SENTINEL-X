"""Run in a fresh Python process with the AI project on PYTHONPATH."""

import os
import secrets
from http.server import BaseHTTPRequestHandler, HTTPServer
from threading import Thread

from fastapi.testclient import TestClient
from opentelemetry import trace
from opentelemetry.proto.collector.trace.v1.trace_service_pb2 import (
    ExportTraceServiceRequest,
)

received = []


class Collector(BaseHTTPRequestHandler):
    def do_POST(self):
        assert self.path == "/v1/traces"
        data = self.rfile.read(int(self.headers["Content-Length"]))
        batch = ExportTraceServiceRequest.FromString(data)
        for resource in batch.resource_spans:
            for scope in resource.scope_spans:
                received.extend(span.name for span in scope.spans)
        self.send_response(200)
        self.end_headers()


with HTTPServer(("127.0.0.1", 0), Collector) as server:
    os.environ["SERVICE_TOKEN"] = secrets.token_hex(32)
    os.environ["OTEL_EXPORTER_OTLP_ENDPOINT"] = f"http://127.0.0.1:{server.server_port}"
    os.environ["AI_MODE"] = "local"
    os.environ["AI_ALLOW_CLOUD"] = "false"
    os.environ["NO_PROXY"] = "localhost,127.0.0.1"
    from app.main import app

    Thread(target=server.serve_forever, daemon=True).start()
    try:
        with TestClient(app) as client:
            assert client.get("/health/ready").status_code == 200
        assert trace.get_tracer_provider().force_flush()
        assert "GET /health/ready" in received, received
        print("PASS OTLP HTTP trace received and decoded", len(received))
    finally:
        server.shutdown()
