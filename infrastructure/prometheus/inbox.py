"""Forward new Prometheus firing alerts to a persistent local operator inbox."""

import json
import os
import time
import urllib.request
from pathlib import Path
from datetime import datetime, timezone

inbox = Path("/inbox")
inbox.mkdir(exist_ok=True)
state = inbox / "active.json"
previous = set(json.loads(state.read_text())) if state.exists() else set()
while True:
    try:
        with urllib.request.urlopen(
            "http://prometheus:9090/api/v1/alerts", timeout=10
        ) as res:
            alerts = json.load(res)["data"]["alerts"]
        current = {a["labels"]["alertname"] for a in alerts if a["state"] == "firing"}
        if (inbox / "drill").exists():
            current.add("SyntheticDeliveryCheck")
        with (inbox / "notifications.jsonl").open("a") as out:
            for name in sorted(previous ^ current):
                record = {
                    "time": datetime.now(timezone.utc).isoformat(),
                    "name": name,
                    "state": "firing" if name in current else "resolved",
                }
                print(json.dumps(record), file=out, flush=True)
                os.fsync(out.fileno())
        tmp = inbox / "active.tmp"
        tmp.write_text(json.dumps(sorted(current)))
        tmp.replace(state)
        previous = current
        (inbox / "drill").unlink(missing_ok=True)
        (inbox / "ready").touch()
    except (OSError, ValueError, KeyError) as e:
        print(type(e).__name__, flush=True)
    time.sleep(10)
