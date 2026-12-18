"""Bounded graph. Only application code can select tools or construct citations."""

from typing import TypedDict
from uuid import UUID
import json
import httpx
import time
from langgraph.graph import StateGraph, START, END
from app.ml.embedding import embed
from pydantic import BaseModel, Field


class State(TypedDict, total=False):
    job: str
    context: dict
    evidence: list
    related: list
    documents: list
    report: dict


class Finding(BaseModel):
    category: str
    description: str
    evidence_ids: list[UUID] = Field(min_length=1)


def facts(evidence):
    findings = []
    for e in evidence:
        if e["evidence_type"] == "DRIFT_REPORT" and e["report"]:
            r = json.loads(e["report"])
            for d in r["drift"]:
                if d["drifted"]:
                    description = (
                        f"{d['feature']} · "
                        + ", ".join(d["reasons"])
                        + f" (reference {d['reference_count']}, observed {d['current_count']})"
                    )
                    findings.append(
                        Finding(
                            category="DATA_DRIFT",
                            description=description,
                            evidence_ids=[e["id"]],
                        )
                    )
        elif e["evidence_type"] == "INDICATOR_MATCH":
            findings.append(
                Finding(
                    category="INDICATOR_MATCH",
                    description="Recorded event matched an approved indicator snapshot. Confirm source and freshness before acting.",
                    evidence_ids=[e["id"]],
                )
            )
    return [f.model_dump(mode="json") for f in findings[:20]]


def report(state):
    findings = facts(state["evidence"])
    hypotheses = []
    missing = []
    if findings:
        refs = list(dict.fromkeys(str(i) for f in findings for i in f["evidence_ids"]))
        drift = any(f["category"] == "DATA_DRIFT" for f in findings)
        alternatives = (
            [
                "An upstream input transformation changed.",
                "The sampled population changed.",
            ]
            if drift
            else [
                "The event reflects suspicious service activity.",
                "The match is benign or the indicator is outdated.",
            ]
        )
        hypotheses = [
            dict(
                description=h,
                status="POSSIBLE",
                supporting_evidence_ids=refs,
                contradicting_evidence_ids=[],
            )
            for h in alternatives
        ]
        missing.append(
            "Deployment timeline and segment-level controls"
            if drift
            else "Independent corroboration from service logs"
        )
    else:
        missing.append("No verifiable detector evidence is attached.")
    return dict(
        investigation_id=state["job"],
        incident_id=state["context"]["incident"]["id"],
        summary=f"{len(findings)} verified observations. Root cause unconfirmed.",
        findings=findings,
        hypotheses=hypotheses,
        missing_evidence=missing,
        documents=[{"id": d["id"], "title": d["title"]} for d in state["documents"]],
        related_ids=[r["id"] for r in state["related"]],
        recommended_actions=[
            dict(
                action_type="DIAGNOSTIC",
                requires_approval=True,
                reason="Check the evidence inventory before changing the system.",
            )
        ],
        provider_metadata={"provider": "deterministic", "model": None},
    )


def investigate(client, job, local_summary=None):
    prefix = "/internal/cortex/" + str(UUID(job))
    deadline = time.monotonic() + 75
    calls = 0

    def tool(name, payload=None):
        nonlocal calls
        calls += 1
        if calls > 5 or time.monotonic() > deadline:
            raise TimeoutError()
        return (
            client.post(prefix + "/tool/" + name, json=payload or {}, timeout=10)
            .raise_for_status()
            .json()
        )

    def plan(s):
        return {"context": tool("get_incident")}

    def collect(s):
        return {
            "evidence": tool("retrieve_evidence"),
            "related": tool("get_related_incidents"),
        }

    def retrieve(s):
        c = s["context"]
        return {
            "documents": tool(
                "knowledge",
                {"vector": embed(c["objective"] + " " + c["incident"]["title"])},
            )
        }

    def synthesize(s):
        result = report(s)
        if local_summary and s["context"]["local_summary"] and result["findings"]:
            try:
                draft = local_summary(result["findings"])
                if draft.get("status") == "OK" and draft.get("provider") in (
                    "ollama",
                    "llamacpp",
                ):
                    result["unverified_local_commentary"] = draft["content"][:1800]
                    result["provider_metadata"] = {
                        k: draft.get(k)
                        for k in ("provider", "model", "latency_ms", "usage")
                    }
            except (ValueError, httpx.HTTPError, TimeoutError):
                pass
        return {"report": result}

    graph = StateGraph(State)
    for name, node in [
        ("plan", plan),
        ("collect", collect),
        ("retrieve", retrieve),
        ("synthesize", synthesize),
    ]:
        graph.add_node(name, node)
    for a, b in [
        (START, "plan"),
        ("plan", "collect"),
        ("collect", "retrieve"),
        ("retrieve", "synthesize"),
        ("synthesize", END),
    ]:
        graph.add_edge(a, b)
    output = graph.compile().invoke({"job": job}, {"recursion_limit": 7})
    if time.monotonic() > deadline:
        raise TimeoutError()
    client.post(
        prefix + "/finish", json=output["report"], timeout=10
    ).raise_for_status()
    return output["report"]
