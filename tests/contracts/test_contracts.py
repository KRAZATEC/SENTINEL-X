import json
from pathlib import Path
from uuid import uuid4

import pytest
from jsonschema import Draft202012Validator, FormatChecker

docs = Path(__file__).resolve().parents[2] / "docs"
uid = str(uuid4())
scope = dict(organization_id=uid, project_id=uid)
time = "2026-01-01T01:02:03Z"
examples = {
    "api/error": dict(
        code="INVALID",
        message="Check version",
        request_id="a",
        correlation_id=uid,
        field_errors=[],
    ),
    "events/envelope": dict(
        **scope,
        event_id=uid,
        event_type="TEST",
        event_version=1,
        occurred_at=time,
        correlation_id=uid,
        source="test",
        data={},
    ),
    "api/incident": dict(
        **scope,
        id=uid,
        title="Change",
        severity="LOW",
        status="OPEN",
        created_at=time,
        evidence_ids=[uid],
    ),
    "api/prediction": dict(
        **scope,
        event_id=uid,
        model_id=uid,
        model_version="v1",
        event_timestamp=time,
        request_id="a",
        features={"value": 3},
        prediction={"value": 0},
        latency_ms=12,
        status="SUCCESS",
    ),
}


@pytest.mark.parametrize("name", examples)
def test_contract(name):
    schema = json.loads((docs / (name + ".schema.json")).read_text())
    Draft202012Validator.check_schema(schema)
    validator = Draft202012Validator(schema, format_checker=FormatChecker())
    valid = examples[name]
    validator.validate(valid)
    assert not validator.is_valid(dict(valid, unknown=True))
    for field in schema["required"]:
        assert not validator.is_valid({k: v for k, v in valid.items() if k != field})
    if "project_id" in valid:
        assert not validator.is_valid(dict(valid, project_id="foreign"))
