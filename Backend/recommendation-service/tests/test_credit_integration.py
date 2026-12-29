"""Tests de l'intégration credit-service (Molka) -> recommendation-service (credit.transferred -> PAID)."""
import asyncio
from datetime import datetime, timezone
from unittest.mock import AsyncMock, MagicMock

from fastapi.testclient import TestClient

from app.credit_integration import (
    CREDIT_QUEUE,
    CREDIT_ROUTING_KEY,
    CreditTransferredEvent,
    record_credit_transferred,
    register_credit_consumer,
)
from app.main import app
from app.security import AuthenticatedUser, get_current_user


def _mock_user(sub="molka-sub", roles=None):
    return AuthenticatedUser(sub=sub, roles=roles or {"USER"})


def test_credit_event_matches_credit_service_contract():
    # JSON tel que publié par credit-service (Instant ISO-8601 ou secondes depuis 1970)
    iso = CreditTransferredEvent.model_validate_json(
        '{"eventId":"exchange-completed-42","exchangeId":42,"fromUserId":"learner-sub",'
        '"toUserId":"teacher-sub","amount":2.00,"occurredAt":"2026-12-29T08:00:00Z"}'
    )
    assert iso.toUserId == "teacher-sub"
    assert iso.amount == 2.0
    assert iso.occurredAt == datetime(2026, 12, 29, 8, 0, tzinfo=timezone.utc)

    epoch = CreditTransferredEvent.model_validate_json(
        '{"exchangeId":43,"fromUserId":"a","toUserId":"b","amount":1,"occurredAt":1798531200.5}'
    )
    assert epoch.occurredAt.year == 2026


def test_record_credit_transferred_creates_paid_relation():
    fake_driver = AsyncMock()
    event = CreditTransferredEvent(
        eventId="evt-1",
        exchangeId=42,
        fromUserId="learner-sub",
        toUserId="teacher-sub",
        amount=2.0,
        occurredAt=datetime(2026, 12, 29, 8, 0, tzinfo=timezone.utc),
    )
    asyncio.run(record_credit_transferred(fake_driver, event))

    cypher = fake_driver.execute_query.call_args.args[0]
    params = fake_driver.execute_query.call_args.kwargs["parameters_"]
    assert "MERGE (l)-[p:PAID {exchangeId: $exchangeId}]->(t)" in cypher
    assert params == {
        "fromUserId": "learner-sub",
        "toUserId": "teacher-sub",
        "exchangeId": 42,
        "amount": 2.0,
        "occurredAt": "2026-12-29T08:00:00+00:00",
    }


def test_credit_consumer_binds_credit_transferred():
    channel = MagicMock()
    queue = MagicMock()
    queue.bind = AsyncMock()
    queue.consume = AsyncMock()
    channel.declare_queue = AsyncMock(return_value=queue)
    exchange = object()

    asyncio.run(register_credit_consumer(channel, exchange, AsyncMock()))

    channel.declare_queue.assert_awaited_once_with(CREDIT_QUEUE, durable=True)
    queue.bind.assert_awaited_once_with(exchange, routing_key=CREDIT_ROUTING_KEY)
    queue.consume.assert_awaited_once()


def test_most_active_teachers_requires_token():
    app.dependency_overrides.clear()
    client = TestClient(app)
    resp = client.get("/api/recommendations/teachers/most-active")
    assert resp.status_code in (401, 403)


def test_most_active_teachers_endpoint_with_mocked_neo4j():
    fake_driver = AsyncMock()
    fake_driver.execute_query.return_value = (
        [
            {"userId": "teacher-sub", "creditsEarned": 6.0, "paidExchanges": 3, "distinctLearners": 2},
            {"userId": "amal-sub", "creditsEarned": 2.0, "paidExchanges": 1, "distinctLearners": 1},
        ],
        None,
        None,
    )
    app.state.neo4j_driver = fake_driver
    app.dependency_overrides[get_current_user] = lambda: _mock_user("molka-sub")
    try:
        client = TestClient(app)
        resp = client.get("/api/recommendations/teachers/most-active?limit=5")
        assert resp.status_code == 200
        data = resp.json()
        assert data[0] == {"userId": "teacher-sub", "creditsEarned": 6.0, "paidExchanges": 3, "distinctLearners": 2}

        cypher = fake_driver.execute_query.call_args.args[0]
        params = fake_driver.execute_query.call_args.kwargs["parameters_"]
        assert "[p:PAID]" in cypher
        assert params == {"limit": 5, "excludeUserId": "molka-sub"}
    finally:
        app.dependency_overrides.clear()
