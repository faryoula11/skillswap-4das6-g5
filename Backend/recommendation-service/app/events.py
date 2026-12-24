from datetime import datetime
from typing import Any

from pydantic import AliasChoices, BaseModel, ConfigDict, Field, model_validator


class ExchangeCompletedEvent(BaseModel):
    model_config = ConfigDict(extra="ignore")

    eventId: str = Field(min_length=1)
    exchangeId: int = Field(gt=0)

    learnerId: str = Field(min_length=1)
    teacherId: str = Field(min_length=1)

    skillId: int = Field(gt=0)
    skillName: str | None = None
    occurredAt: datetime | None = None


class UserSkillEvent(BaseModel):
    model_config = ConfigDict(extra="ignore")

    eventId: str | None = None
    eventType: str

    userSkillId: int | None = None
    userId: str
    skillId: int

    skillName: str | None = None
    type: str
    level: str | None = None
    occurredAt: datetime | None = None


class ReviewCreatedEvent(BaseModel):
    """Contrat JSON publié par review-service (Malek) sur skillswap.events (review.created)."""
    model_config = ConfigDict(extra="ignore", populate_by_name=True)

    eventId: str | None = None
    reviewId: int | None = None
    exchangeId: int | None = None

    reviewerId: str = Field(min_length=1)
    reviewedId: str = Field(
        min_length=1,
        validation_alias=AliasChoices("reviewedId", "ratedUserId"),
    )

    skillId: int | None = None
    rating: int = Field(
        ge=1,
        le=5,
        validation_alias=AliasChoices("rating", "score"),
    )
    occurredAt: datetime | None = None


class ForumTopicCreatedEvent(BaseModel):
    """Contrat JSON publié par forum-service (Wiem) sur skillswap.events (forum.topic.created).

    forum-service envoie une enveloppe :
    { "eventId", "type", "occurredAt", "payload": { "topicId", "skillId", "exchangeId", "authorId", "title" } }
    Le validateur ci-dessous "aplatit" le payload pour lire les champs directement.
    """
    model_config = ConfigDict(extra="ignore")

    eventId: str | None = None
    type: str | None = None
    occurredAt: datetime | None = None

    topicId: int = Field(gt=0)
    skillId: int = Field(gt=0)
    authorId: str = Field(min_length=1)
    title: str | None = None
    exchangeId: int | None = None

    @model_validator(mode="before")
    @classmethod
    def flatten_payload(cls, data: Any) -> Any:
        if isinstance(data, dict) and isinstance(data.get("payload"), dict):
            return {**data, **data["payload"]}
        return data


class CertificateEvent(BaseModel):
    """Contrat JSON publié par learning-service (Emna) sur skillswap.events
    (certificate.issued et certificate.revoked). Le type est porté par la routing key."""
    model_config = ConfigDict(extra="ignore")

    eventId: str | None = None
    occurredAt: datetime | None = None

    certificateCode: str = Field(min_length=1)
    learnerId: str = Field(min_length=1)
    skillId: int = Field(gt=0)
    score: float | None = None
    badge: str | None = None
