"""Explicit, labelled local demonstration. Creates durable sample records for your account."""

from getpass import getpass
from pathlib import Path
from uuid import uuid4
import sys
import time
import httpx

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "sdk/python"))
from sentinelx import SentinelClient


def run():
    url = "http://127.0.0.1:8080"
    with httpx.Client(
        base_url=url + "/api/v1/",
        headers={"X-Sentinel-Request": "1"},
        trust_env=False,
        timeout=60,
    ) as api:

        def post(path, body):
            return (
                api.post(path, json=body, headers={"Idempotency-Key": str(uuid4())})
                .raise_for_status()
                .json()
            )

        auth = post(
            "auth/login",
            {
                "email": input("Local account email: "),
                "password": getpass("Password: "),
            },
        )
        api.headers["Authorization"] = "Bearer " + auth["accessToken"]
        try:
            org = post("organizations", {"name": "Synthetic lab " + str(uuid4())[:6]})
            api.headers["X-Organization-Id"] = org["id"]
            project = post(
                "projects", {"name": "Synthetic monitoring", "environment": "TEST"}
            )
            model = post(
                "models?projectId=" + project["id"],
                {"name": "Synthetic classifier", "framework": "SDK fixture"},
            )
            path = "models/" + model["id"]
            v = post(
                path + "/versions",
                {
                    "version": "1.0",
                    "inputSchema": {"amount": "NUMBER", "segment": "STRING"},
                },
            )
            base = "versions/" + v["id"]
            post(
                base + "/baselines",
                {
                    "task": "classification",
                    "samples": [{"amount": i, "segment": "A"} for i in range(60)],
                },
            )
            key = post(base + "/keys", {})
            try:
                with SentinelClient(url, key["api_key"], timeout=60) as sdk:
                    for shift in (0, 500):
                        events = [
                            sdk.prediction(
                                features={"amount": i + shift, "segment": "A"},
                                prediction={"label": "ok", "probability": 0.85},
                                latency_ms=10 + i / 3 + shift / 10,
                            )
                            for i in range(60)
                        ]
                        sdk.send(events)
            finally:
                api.delete(base + "/keys/" + key["id"]).raise_for_status()
            print(
                "Open organization",
                org["name"],
                "and select Open project, then Monitoring in Synthetic monitoring.",
            )
            for _ in range(90):
                windows = api.get(path + "/health").raise_for_status().json()
                if len(windows) == 2 and all(w["state"] != "PENDING" for w in windows):
                    print([(w["state"], w["incident_id"]) for w in windows])
                    return
                time.sleep(2)
            raise TimeoutError(
                "Monitoring is still pending. Inspect the monitor container."
            )
        finally:
            api.post("auth/logout").raise_for_status()


if __name__ == "__main__":
    run()
