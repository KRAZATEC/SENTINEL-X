"""One ingestion key per model version. One submitted batch per evaluation window."""

from datetime import datetime, timezone
from uuid import uuid4
import random
import time
import json
import math
from urllib.parse import urlparse
import httpx


class SentinelClient:
    def __init__(
        self,
        endpoint,
        api_key,
        *,
        timeout=15,
        retries=2,
        redact=(),
        buffer_size=0,
        transport=None,
    ):
        url = urlparse(endpoint)
        if url.scheme != "https" and not (
            url.scheme == "http" and url.hostname in {"127.0.0.1", "localhost", "::1"}
        ):
            raise ValueError("Remote ingestion requires HTTPS")
        if (
            not api_key.startswith("sx_")
            or not 0 <= retries <= 5
            or not 0 <= buffer_size <= 512
        ):
            raise ValueError("Invalid ingestion configuration")
        self._http = httpx.Client(
            base_url=endpoint.rstrip("/") + "/api/v1/",
            headers={"X-Project-Key": api_key, "X-Sentinel-Request": "1"},
            timeout=timeout,
            transport=transport,
            trust_env=False,
        )
        self.redact = set(redact)
        self.retries = retries
        self.limit = buffer_size
        self.pending = []
        self.batch_id = str(uuid4())

    def prediction(
        self,
        *,
        features,
        prediction,
        latency_ms,
        status="SUCCESS",
        ground_truth=None,
        event_id=None,
        event_timestamp=None,
        request_id=None,
        label_source=None,
    ):
        if (
            not isinstance(features, dict)
            or not 1 <= len(features) <= 128
            or not math.isfinite(latency_ms)
            or not 0 <= latency_ms <= 86400000
            or status not in ("SUCCESS", "ERROR")
        ):
            raise ValueError("Invalid telemetry")
        output = dict(prediction)
        if "label" in output:
            output["value"] = output.pop("label")
        if "probability" in output:
            output["confidence"] = output.pop("probability")
        if "value" not in output or not set(output) <= {
            "value",
            "confidence",
            "probabilities",
        }:
            raise ValueError("Invalid prediction")
        event = dict(
            event_id=event_id or str(uuid4()),
            request_id=request_id or str(uuid4()),
            event_timestamp=event_timestamp or datetime.now(timezone.utc).isoformat(),
            features={k: None if k in self.redact else v for k, v in features.items()},
            prediction=output,
            latency_ms=latency_ms,
            status=status,
            ground_truth=ground_truth,
        )
        if label_source:
            event["label_source"] = label_source
        json.dumps(event, allow_nan=False)
        return event

    def send(self, events, *, batch_id=None):
        if not 1 <= len(events) <= 512:
            raise ValueError("Expected 1 to 512 events")
        rows = [
            {
                **r,
                "features": {
                    k: None if k in self.redact else v for k, v in r["features"].items()
                },
            }
            for r in events
        ]
        payload = json.dumps(
            dict(batch_id=batch_id or str(uuid4()), events=rows),
            allow_nan=False,
            separators=(",", ":"),
        ).encode()
        if len(payload) > 750000:
            raise ValueError("Split this batch before sending")
        for attempt in range(self.retries + 1):
            try:
                response = self._http.post(
                    "telemetry/predictions",
                    content=payload,
                    headers={"Content-Type": "application/json"},
                )
                response.raise_for_status()
                return response.json()
            except httpx.HTTPStatusError as err:
                if (
                    err.response.status_code not in (429, 500, 502, 503, 504)
                    or attempt == self.retries
                ):
                    raise
            except httpx.TransportError:
                if attempt == self.retries:
                    raise
            time.sleep(0.2 * (2**attempt) + random.uniform(0, 0.1))

    def log_prediction(self, **kwargs):
        if self.pending and len(self.pending) >= max(1, self.limit):
            raise BufferError("Call flush to retry pending telemetry")
        self.pending.append(self.prediction(**kwargs))
        if len(self.pending) >= self.limit:
            return self.flush()

    def flush(self):
        if not self.pending:
            return None
        result = self.send(self.pending, batch_id=self.batch_id)
        self.pending.clear()
        self.batch_id = str(uuid4())
        return result

    def close(self):
        self._http.close()

    def __enter__(self):
        return self

    def __exit__(self, kind, *args):
        try:
            if kind is None:
                self.flush()
        finally:
            self.close()
