"""Consommateur learning-service : certificate.issued / certificate.revoked -> CERTIFIED_IN."""
import asyncio
import json
from contextlib import asynccontextmanager
from types import SimpleNamespace
from unittest.mock import AsyncMock

import pytest

from app import rabbitmq

# Messages tels que publiés par learning-service (RabbitEventPublisher) : champs à plat, sans type
ISSUED = {
    "eventId": "c1",
    "occurredAt": "2026-12-24T10:00:00.123456Z",
    "certificateCode": "LRN-2026-ABCDEF",
    "learnerId": "learner-sub",
    "skillId": 4,
    "exchangeId": 1,
    "score": 100,
    "badge": "GOLD",
    "issuedAt": "2026-12-24T10:00:00.120Z",
}
REVOKED = {
    "eventId": "c2",
    "occurredAt": "2026-12-24T11:00:00Z",
    "certificateCode": "LRN-2026-ABCDEF",
    "learnerId": "learner-sub",
    "skillId": 4,
    "reason": "Fraude",
}


class FakeMessage:
    def __init__(self, routing_key, body):
        self.routing_key = routing_key
        self.body = body if isinstance(body, bytes) else json.dumps(body).encode()

    @asynccontextmanager
    async def process(self, requeue=False):
        yield


def consume(monkeypatch, driver, *messages):
    """Démarre les vrais consommateurs sur un faux RabbitMQ, puis livre les messages."""
    queues = {}

    async def declare_queue(name, durable):
        queues[name] = AsyncMock()
        return queues[name]

    channel = AsyncMock()
    channel.declare_queue.side_effect = declare_queue
    connection = AsyncMock()
    connection.channel.return_value = channel
    monkeypatch.setattr(rabbitmq.aio_pika, "connect_robust", AsyncMock(return_value=connection))
    monkeypatch.setattr(rabbitmq, "asyncio", SimpleNamespace(sleep=AsyncMock()))

    async def scenario():
        await rabbitmq.start_consumers(driver)
        handler = queues[rabbitmq.CERTIFICATE_QUEUE].consume.call_args.args[0]
        for message in messages:
            await handler(message)

    asyncio.run(scenario())
    return queues[rabbitmq.CERTIFICATE_QUEUE]


def test_queue_listens_to_both_certificate_events(monkeypatch):
    queue = consume(monkeypatch, AsyncMock())
    keys = [call.kwargs["routing_key"] for call in queue.bind.call_args_list]
    assert keys == ["certificate.issued", "certificate.revoked"]


def test_issued_creates_certified_in(monkeypatch):
    driver = AsyncMock()
    consume(monkeypatch, driver, FakeMessage("certificate.issued", ISSUED))

    call = driver.execute_query.call_args
    assert "MERGE (m)-[c:CERTIFIED_IN" in call.args[0]
    params = call.kwargs["parameters_"]
    assert params["learnerId"] == "learner-sub"
    assert params["skillId"] == 4
    assert params["certificateCode"] == "LRN-2026-ABCDEF"
    assert params["score"] == 100
    assert params["badge"] == "GOLD"


def test_issued_without_badge_is_accepted(monkeypatch):
    driver = AsyncMock()
    consume(monkeypatch, driver, FakeMessage("certificate.issued", {**ISSUED, "badge": None}))
    assert driver.execute_query.call_args.kwargs["parameters_"]["badge"] is None


def test_revoked_deletes_only_this_certificate(monkeypatch):
    driver = AsyncMock()
    consume(monkeypatch, driver, FakeMessage("certificate.revoked", REVOKED))

    call = driver.execute_query.call_args
    assert "DELETE c" in call.args[0]
    assert "MERGE" not in call.args[0]
    assert call.kwargs["parameters_"]["certificateCode"] == "LRN-2026-ABCDEF"


def test_same_event_is_processed_once(monkeypatch):
    driver = AsyncMock()
    message = FakeMessage("certificate.issued", ISSUED)
    consume(monkeypatch, driver, message, message)
    assert driver.execute_query.await_count == 1


def test_invalid_event_is_ignored(monkeypatch):
    driver = AsyncMock()
    without_learner = {k: v for k, v in ISSUED.items() if k != "learnerId"}
    consume(
        monkeypatch,
        driver,
        FakeMessage("certificate.issued", b"pas du json"),
        FakeMessage("certificate.issued", without_learner),
    )
    driver.execute_query.assert_not_awaited()


def test_neo4j_failure_is_raised_so_the_message_is_requeued(monkeypatch):
    driver = AsyncMock()
    driver.execute_query.side_effect = RuntimeError("Neo4j arrêté")
    with pytest.raises(RuntimeError):
        consume(monkeypatch, driver, FakeMessage("certificate.issued", ISSUED))
