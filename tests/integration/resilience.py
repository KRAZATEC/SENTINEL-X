import time
from uuid import uuid4
from pathlib import Path
import sys
import httpx
import pytest
from test_enterprise import client, call, login, credentials

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "sdk/python"))
from sentinelx import SentinelClient


def exercise(client):
    c = client
    login(c, credentials())
    org = call(c, "POST", "/organizations", json={"name": "Synthetic monitoring"})["id"]
    c.headers["X-Organization-Id"] = org
    project = call(
        c, "POST", "/projects", json={"name": "Drift", "environment": "TEST"}
    )["id"]
    model = call(
        c,
        "POST",
        "/models?projectId=" + project,
        json={"name": "Synthetic classifier", "framework": "sklearn"},
    )["id"]
    prefix = "/models/" + model
    version = call(
        c,
        "POST",
        prefix + "/versions",
        json={"version": "v1", "inputSchema": {"amount": "NUMBER", "kind": "STRING"}},
    )["id"]
    path = "/versions/" + version
    samples = [{"amount": i, "kind": "A"} for i in range(60)]
    call(
        c,
        "POST",
        path + "/baselines",
        json={"task": "classification", "samples": samples},
    )
    key = call(c, "POST", path + "/keys")

    def wait(window, revision=1):
        for _ in range(120):
            for row in call(c, "GET", prefix + "/health"):
                if (
                    row["id"] == window
                    and row["revision"] == revision
                    and row["state"] != "PENDING"
                ):
                    return row
            time.sleep(2)
        pytest.fail("No completed result for " + window)

    def assert_rejected(code, rows):
        with pytest.raises(httpx.HTTPStatusError) as err:
            sdk.send(rows)
        assert err.value.response.status_code == code

    with SentinelClient(
        str(c.base_url.copy_with(path="/")), key["api_key"], timeout=40
    ) as sdk:

        def events(shift):
            return [
                sdk.prediction(
                    features={"amount": i + shift, "kind": "A"},
                    prediction={"value": "ok"},
                    latency_ms=i + 1,
                )
                for i in range(60)
            ]

        import concurrent.futures as cf
        import json, math, os, subprocess
        from statistics import median
        import re

        worker = os.environ["SX_DRILL_WORKER"]
        assert re.fullmatch("sx-check-[a-f0-9]{32}-monitor", worker)

        def submit(_):
            start = time.monotonic()
            result = sdk.send(events(0))
            return result["window_id"], round(1000 * (time.monotonic() - start))

        def control(op):
            subprocess.run(["docker", op, worker], check=True, timeout=100)

        wait(submit(0)[0])
        control("stop")
        try:
            lost = submit(0)[0]
            time.sleep(3)
            assert any(
                x["id"] == lost and x["state"] == "PENDING"
                for x in call(c, "GET", prefix + "/health")
            )
        finally:
            control("start")
        start = time.monotonic()
        assert wait(lost)["state"] == "HEALTHY"
        print(
            "Worker restart recovery seconds",
            round(time.monotonic() - start, 2),
            flush=True,
        )
        for concurrency, seconds, delay in [(2, 120, 3), (6, 30, 2)]:
            times = []
            ids = set()
            errors = []
            start = time.monotonic()
            with cf.ThreadPoolExecutor(concurrency) as pool:
                while time.monotonic() - start < seconds:
                    cycle = time.monotonic()
                    futures = [pool.submit(submit, i) for i in range(concurrency)]
                    for future in futures:
                        try:
                            wid, ms = future.result()
                            ids.add(wid)
                            times.append(ms)
                        except Exception as e:
                            errors.append(type(e).__name__)
                    time.sleep(max(0, delay - (time.monotonic() - cycle)))
            times.sort()
            print(
                json.dumps(
                    dict(
                        concurrency=concurrency,
                        seconds=round(time.monotonic() - start, 2),
                        accepted=len(ids),
                        errors=len(errors),
                        p95_ms=times[math.ceil(0.95 * len(times)) - 1]
                        if times
                        else None,
                        first_error=errors[:1],
                    )
                ),
                flush=True,
            )
            assert times and len(ids) == len(times) and not errors


if __name__ == "__main__":
    import os

    with httpx.Client(
        base_url=os.environ["SENTINEL_TEST_URL"] + "/api/v1",
        timeout=60,
        headers={"X-Sentinel-Request": "1"},
    ) as c:
        exercise(c)
