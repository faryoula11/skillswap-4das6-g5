from datetime import datetime
from pydantic import BaseModel, ConfigDict, Field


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