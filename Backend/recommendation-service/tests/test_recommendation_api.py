import asyncio
from unittest.mock import AsyncMock

import pytest
from fastapi.testclient import TestClient
from neo4j.exceptions import ServiceUnavailable

from app.events import (
    ExchangeCompletedEvent,
    ForumTopicCreatedEvent,
    ReviewCreatedEvent,
    UserSkillEvent,
)
from app.graph_service import remove_review_rating
from app.main import app
from app.security import AuthenticatedUser, extract_keycloak_roles, get_current_user


def _mock_user(sub="amal-sub", roles=None):
    return AuthenticatedUser(sub=sub, roles=roles or {"USER"})


def test_events_validation_and_aliases():
    us = UserSkillEvent(
        eventId="e1",
        eventType="userskill.created",
        userSkillId=10,
        userId="amal-sub",
        skillId=1,
        skillName="Spring Boot",
        type="OFFERED",
        level="EXPERT",
    )
    assert us.skillId == 1

    ex = ExchangeCompletedEvent(
        eventId="e2",
        exchangeId=42,
        learnerId="feryel-sub",
        teacherId="amal-sub",
        skillId=1,
        skillName="Spring Boot",
    )
    assert ex.exchangeId == 42

    # Vérifie la compatibilité avec "rating"/"reviewedId" ET les alias "score"/"ratedUserId"
    rev = ReviewCreatedEvent.model_validate(
        {
            "eventId": "e3",
            "eventType": "review.created",
            "exchangeId": 42,
            "reviewerId": "feryel-sub",
            "ratedUserId": "amal-sub",
            "skillId": 1,
            "score": 5,
        }
    )
    assert rev.reviewedId == "amal-sub"
    assert rev.rating == 5
    assert rev.eventType == "review.created"

    rev_deleted = ReviewCreatedEvent.model_validate(
        {
            "eventId": "e4",
            "eventType": "review.deleted",
            "exchangeId": 42,
            "reviewerId": "feryel-sub",
            "reviewedId": "amal-sub",
            "skillId": 1,
        }
    )
    assert rev_deleted.eventType == "review.deleted"
    assert rev_deleted.rating is None


def test_remove_review_rating_deletes_rated_relation():
    fake_driver = AsyncMock()
    event = ReviewCreatedEvent(
        eventId="e5",
        eventType="review.deleted",
        exchangeId=42,
        reviewerId="feryel-sub",
        reviewedId="amal-sub",
        skillId=1,
    )
    asyncio.run(remove_review_rating(fake_driver, event))
    fake_driver.execute_query.assert_awaited_once()
    cypher, kwargs = fake_driver.execute_query.call_args.args[0], fake_driver.execute_query.call_args.kwargs
    assert "DELETE rt" in cypher
    assert kwargs["parameters_"] == {
        "reviewerId": "feryel-sub",
        "reviewedId": "amal-sub",
        "exchangeId": 42,
    }


def test_forum_event_envelope_is_flattened():
    # Message tel que publié par forum-service (Java) : enveloppe + payload, date en secondes
    body = (
        '{"eventId":"f1","type":"ForumTopicCreated","occurredAt":1766234567.123,'
        '"payload":{"topicId":7,"skillId":4,"exchangeId":null,"authorId":"wiem-sub",'
        '"title":"Comment débuter en Python ?"}}'
    )
    event = ForumTopicCreatedEvent.model_validate_json(body)
    assert event.eventId == "f1"
    assert event.topicId == 7
    assert event.skillId == 4
    assert event.authorId == "wiem-sub"
    assert event.exchangeId is None
    assert event.occurredAt is not None


def test_extract_keycloak_roles():
    payload = {
        "realm_access": {"roles": ["user", "offline_access"]},
        "resource_access": {"skill-service": {"roles": ["ROLE_admin"]}},
    }
    roles = extract_keycloak_roles(payload)
    assert "USER" in roles
    assert "ADMIN" in roles


def test_unauthenticated_request_returns_401():
    app.dependency_overrides.clear()
    client = TestClient(app)
    resp = client.get("/api/recommendations/skills")
    assert resp.status_code == 401


def test_recommend_skills_and_teachers_with_mocked_neo4j():
    fake_driver = AsyncMock()
    fake_driver.execute_query.return_value = (
        [
            {
                "skillId": 4,
                "skillName": "Docker",
                "similarPeers": 3,
                "availableMentors": 2,
            }
        ],
        None,
        None,
    )
    app.state.neo4j_driver = fake_driver
    app.dependency_overrides[get_current_user] = lambda: _mock_user("amal-sub", {"USER"})

    try:
        client = TestClient(app)
        resp = client.get("/api/recommendations/skills?limit=5")
        assert resp.status_code == 200
        data = resp.json()
        assert len(data) == 1
        assert data[0]["skillId"] == 4
        assert data[0]["skillName"] == "Docker"
        assert data[0]["similarPeersCount"] == 3

        fake_driver.execute_query.return_value = (
            [
                {
                    "userId": "feryel-sub",
                    "skillId": 1,
                    "skillName": "Spring Boot",
                    "level": "EXPERT",
                    "avgRating": 4.9,
                    "exchangesCount": 6,
                }
            ],
            None,
            None,
        )
        resp_teachers = client.get("/api/recommendations/teachers?skillId=1&limit=5")
        assert resp_teachers.status_code == 200
        teachers = resp_teachers.json()
        assert teachers[0]["userId"] == "feryel-sub"
        assert teachers[0]["averageRating"] == 4.9

        teacher_cypher = fake_driver.execute_query.call_args.args[0]
        teacher_params = fake_driver.execute_query.call_args.kwargs["parameters_"]
        assert "r.skillId = $skillId OR r.skillId = 0" in teacher_cypher
        assert "t.userId <> $excludeUserId" in teacher_cypher
        assert teacher_params == {"skillId": 1, "limit": 5, "excludeUserId": "amal-sub"}
    finally:
        app.dependency_overrides.clear()


def test_stats_requires_admin_role():
    fake_driver = AsyncMock()
    fake_driver.execute_query.return_value = (
        [
            {
                "totalMembers": 8,
                "totalSkills": 14,
                "totalOffers": 20,
                "totalWants": 12,
                "totalLearned": 6,
                "totalRated": 5,
            }
        ],
        None,
        None,
    )
    app.state.neo4j_driver = fake_driver
    client = TestClient(app)

    try:
        app.dependency_overrides[get_current_user] = lambda: _mock_user("user-1", {"USER"})
        assert client.get("/api/recommendations/stats").status_code == 403

        app.dependency_overrides[get_current_user] = lambda: _mock_user("admin-1", {"ADMIN"})
        resp = client.get("/api/recommendations/stats")
        assert resp.status_code == 200
        assert resp.json()["totalMembers"] == 8
        assert resp.json()["totalOffersRelations"] == 20
    finally:
        app.dependency_overrides.clear()


def test_neo4j_unavailable_returns_503():
    fake_driver = AsyncMock()
    fake_driver.execute_query.side_effect = ServiceUnavailable("Neo4j offline")
    app.state.neo4j_driver = fake_driver
    app.dependency_overrides[get_current_user] = lambda: _mock_user("amal-sub", {"USER"})

    try:
        client = TestClient(app)
        resp = client.get("/api/recommendations/skills")
        assert resp.status_code == 503
        assert resp.json()["status"] == 503
    finally:
        app.dependency_overrides.clear()
