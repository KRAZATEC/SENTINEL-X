from unittest.mock import MagicMock, Mock

import pytest

from app.messaging import delivery


def test_consumer_exits_on_sustained_assignment_loss(monkeypatch, tmp_path):
    monkeypatch.setenv("SERVICE_TOKEN", "synthetic")
    monkeypatch.delenv("CREATE_LOCAL_TOPICS", raising=False)
    consumer = MagicMock()
    consumer.poll.return_value = None
    consumer.assignment.side_effect = [[], [], [1], [], [], []]
    monkeypatch.setattr(delivery, "Consumer", lambda config: consumer)
    monkeypatch.setattr(delivery, "Producer", Mock())
    monkeypatch.setattr(delivery, "httpx", MagicMock())
    monkeypatch.setattr(delivery, "Path", lambda path: tmp_path / "heartbeat")
    clock = Mock()
    clock.monotonic.side_effect = [0, 149, 200, 349, 350]
    monkeypatch.setattr(delivery, "time", clock)
    with pytest.raises(RuntimeError, match="assignment unavailable"):
        delivery.consume("fixture", Mock(), "monitor")
    assert consumer.poll.call_count == 6
    assert (tmp_path / "heartbeat").exists()
    consumer.close.assert_called_once()
