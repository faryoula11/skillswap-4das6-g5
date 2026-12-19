from datetime import datetime
from pydantic import AliasChoices, BaseModel, ConfigDict, Field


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
