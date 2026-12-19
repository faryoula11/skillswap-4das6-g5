from datetime import datetime, timezone

from app.events import ExchangeCompletedEvent
from app.events import UserSkillEvent


async def record_exchange_completed(driver, event: ExchangeCompletedEvent):

    cypher = """
        MERGE (l:Member {userId: $learnerId})
        MERGE (t:Member {userId: $teacherId})
        MERGE (s:Skill {skillId: $skillId})
        ON CREATE SET s.name = $skillName

        MERGE (l)-[lr:LEARNED {exchangeId: $exchangeId}]->(s)
        ON CREATE SET lr.completedAt = datetime($occurredAt)

        MERGE (t)-[tr:TAUGHT {exchangeId: $exchangeId}]->(s)
        ON CREATE SET tr.completedAt = datetime($occurredAt)
    """

    occurred_at = event.occurredAt or datetime.now(timezone.utc)

    await driver.execute_query(
        cypher,
        parameters_={
            "learnerId": event.learnerId,
            "teacherId": event.teacherId,
            "skillId": event.skillId,
            "skillName": event.skillName or f"Skill #{event.skillId}",
            "exchangeId": event.exchangeId,
            "occurredAt": occurred_at.isoformat()
        },
        database_="neo4j"
    )

async def upsert_user_skill(driver, event: UserSkillEvent):

    if event.type.upper() == "OFFERED":
        relation = "OFFERS"
        default_level = "INTERMEDIATE"

    elif event.type.upper() == "WANTED":
        relation = "WANTS"
        default_level = "BEGINNER"

    else:
        return

    cypher = f"""
        MERGE (m:Member {{userId: $userId}})
        SET m.updatedAt = datetime()

        MERGE (s:Skill {{skillId: $skillId}})
        SET s.name = $skillName

        MERGE (m)-[r:{relation}]->(s)
        SET r.userSkillId = $userSkillId,
            r.level = $level,
            r.since = datetime()
    """

    await driver.execute_query(
        cypher,
        parameters_={
            "userId": event.userId,
            "skillId": event.skillId,
            "skillName": event.skillName or f"Skill #{event.skillId}",
            "userSkillId": event.userSkillId or 0,
            "level": event.level or default_level
        },
        database_="neo4j"
    )

async def remove_user_skill_relation(driver, event: UserSkillEvent):

    if event.type.upper() == "OFFERED":
        relation = "OFFERS"

    elif event.type.upper() == "WANTED":
        relation = "WANTS"

    else:
        return

    cypher = f"""
        MATCH (m:Member {{userId: $userId}})
              -[r:{relation}]->
              (s:Skill {{skillId: $skillId}})
        DELETE r
    """

    await driver.execute_query(
        cypher,
        parameters_={
            "userId": event.userId,
            "skillId": event.skillId
        },
        database_="neo4j"
    )