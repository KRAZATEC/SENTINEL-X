"""Consume only immutable job references. Java owns state and the publication outbox."""

import json
import logging
import os
from uuid import UUID

from pydantic import ValidationError
from app.ml.monitoring import Window, evaluate


def process(client, data):
    if data["event_type"] != "PREDICTIONS":
        raise ValueError()
    job = str(UUID(data["data"]["window_id"]))
    url = (
        "/internal/monitoring/"
        + job
        + "?revision="
        + str(int(data["data"]["revision"]))
    )
    response = client.get(url)
    if response.status_code in (404, 204):
        return
    response.raise_for_status()
    try:
        result = evaluate(Window.model_validate(response.json()))
    except ValidationError:
        result = {"state": "INVALID"}
    client.post(url, json=result).raise_for_status()
    logging.info(
        json.dumps(
            dict(job=job, state=result["state"], correlation_id=data["correlation_id"])
        )
    )


if __name__ == "__main__":
    from app.messaging.delivery import consume

    logging.basicConfig(level=logging.INFO, format="%(message)s")
    logging.getLogger("httpx").setLevel(logging.WARNING)
    consume(
        os.getenv("PREDICTION_TOPIC", "telemetry.predictions.v1"), process, "monitor"
    )
