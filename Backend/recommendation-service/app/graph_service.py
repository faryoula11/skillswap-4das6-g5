from datetime import datetime, timezone
from typing import List

from app.events import (
    CertificateEvent,
    ExchangeCompletedEvent,
    ForumTopicCreatedEvent,
    ReviewCreatedEvent,
    UserSkillEvent,
)
from app.schemas import (
    GraphStatsResponse,
    RecommendedSkillResponse,
    RecommendedTeacherResponse,
)


# =============================================================================
# 1. Mises à jour du graphe depuis RabbitMQ (Exchange, Skill, Review)
# =============================================================================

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
            "occurredAt": occurred_at.isoformat(),
        },
        database_="neo4j",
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
            "level": event.level or default_level,
        },
        database_="neo4j",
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
            "skillId": event.skillId,
        },
        database_="neo4j",
    )


async def record_review_created(driver, event: ReviewCreatedEvent):
    """Crée ou met à jour la relation RATED dans Neo4j depuis review.created (review-service)."""
    cypher = """
        MERGE (r:Member {userId: $reviewerId})
        MERGE (t:Member {userId: $reviewedId})
        MERGE (r)-[rt:RATED {exchangeId: $exchangeId}]->(t)
        SET rt.score = $rating,
            rt.skillId = $skillId,
            rt.ratedAt = datetime($occurredAt)
    """

    occurred_at = event.occurredAt or datetime.now(timezone.utc)

    await driver.execute_query(
        cypher,
        parameters_={
            "reviewerId": event.reviewerId,
            "reviewedId": event.reviewedId,
            "exchangeId": event.exchangeId or 0,
            "skillId": event.skillId or 0,
            "rating": event.rating,
            "occurredAt": occurred_at.isoformat(),
        },
        database_="neo4j",
    )


async def record_forum_topic_created(driver, event: ForumTopicCreatedEvent):
    """Crée la relation ASKED_ABOUT depuis forum.topic.created (forum-service) :
    le membre a posé une question sur cette compétence = signal d'intérêt."""
    cypher = """
        MERGE (m:Member {userId: $authorId})
        MERGE (s:Skill {skillId: $skillId})
        ON CREATE SET s.name = $skillName

        MERGE (m)-[q:ASKED_ABOUT {topicId: $topicId}]->(s)
        ON CREATE SET q.title = $title,
                      q.askedAt = datetime($occurredAt)
    """

    occurred_at = event.occurredAt or datetime.now(timezone.utc)

    await driver.execute_query(
        cypher,
        parameters_={
            "authorId": event.authorId,
            "skillId": event.skillId,
            "skillName": f"Skill #{event.skillId}",
            "topicId": event.topicId,
            "title": event.title or "",
            "occurredAt": occurred_at.isoformat(),
        },
        database_="neo4j",
    )


async def record_certificate_issued(driver, event: CertificateEvent):
    """Crée la relation CERTIFIED_IN depuis certificate.issued (learning-service) :
    le membre a prouvé par un quiz qu'il maîtrise cette compétence."""
    cypher = """
        MERGE (m:Member {userId: $learnerId})
        MERGE (s:Skill {skillId: $skillId})
        ON CREATE SET s.name = $skillName

        MERGE (m)-[c:CERTIFIED_IN {certificateCode: $certificateCode}]->(s)
        SET c.score = $score,
            c.badge = $badge,
            c.certifiedAt = datetime($occurredAt)
    """

    occurred_at = event.occurredAt or datetime.now(timezone.utc)

    await driver.execute_query(
        cypher,
        parameters_={
            "learnerId": event.learnerId,
            "skillId": event.skillId,
            "skillName": f"Skill #{event.skillId}",
            "certificateCode": event.certificateCode,
            "score": event.score,
            "badge": event.badge,
            "occurredAt": occurred_at.isoformat(),
        },
        database_="neo4j",
    )


async def remove_certificate(driver, event: CertificateEvent):
    """Supprime la relation CERTIFIED_IN du certificat révoqué (certificate.revoked)."""
    cypher = """
        MATCH (:Member {userId: $learnerId})
              -[c:CERTIFIED_IN {certificateCode: $certificateCode}]->
              (:Skill {skillId: $skillId})
        DELETE c
    """

    await driver.execute_query(
        cypher,
        parameters_={
            "learnerId": event.learnerId,
            "skillId": event.skillId,
            "certificateCode": event.certificateCode,
        },
        database_="neo4j",
    )


# =============================================================================
# 2. Requêtes Cypher de recommandation (Tableau 30 - Dossier Technique)
# =============================================================================

async def recommend_skills_for_user(
    driver,
    user_id: str,
    limit: int = 5,
) -> List[RecommendedSkillResponse]:
    safe_limit = max(1, min(limit, 50))

    collaborative_cypher = """
        MATCH (me:Member {userId: $userId})-[:LEARNED|OFFERS|WANTS|ASKED_ABOUT]->(shared:Skill)<-[:LEARNED|OFFERS|WANTS|ASKED_ABOUT]-(peer:Member)
        WHERE peer.userId <> $userId
        MATCH (peer)-[:LEARNED|OFFERS]->(rec:Skill)
        WHERE NOT (me)-[:OFFERS|LEARNED]->(rec)
        OPTIONAL MATCH (mentor:Member)-[:OFFERS]->(rec)
        WHERE mentor.userId <> $userId
        WITH rec, count(DISTINCT peer) AS similarPeers, count(DISTINCT mentor) AS availableMentors
        ORDER BY similarPeers DESC, availableMentors DESC, rec.name ASC
        LIMIT $limit
        RETURN rec.skillId AS skillId,
               rec.name AS skillName,
               similarPeers,
               availableMentors
    """

    records, _, _ = await driver.execute_query(
        collaborative_cypher,
        parameters_={"userId": user_id, "limit": safe_limit},
        database_="neo4j",
    )

    if records:
        return [
            RecommendedSkillResponse(
                skillId=int(rec["skillId"]),
                skillName=str(rec["skillName"] or f"Skill #{rec['skillId']}"),
                similarPeersCount=int(rec["similarPeers"] or 0),
                availableMentorsCount=int(rec["availableMentors"] or 0),
                reason=(
                    f"Recommandée par filtrage collaboratif : {int(rec['similarPeers'] or 0)} "
                    f"membre(s) au profil similaire maîtrisent ou ont appris cette compétence."
                ),
            )
            for rec in records
        ]

    # Repli pour un nouveau membre sans voisinage : compétences les plus offertes
    fallback_cypher = """
        MATCH (mentor:Member)-[:OFFERS]->(rec:Skill)
        WHERE mentor.userId <> $userId
          AND NOT EXISTS {
            MATCH (me:Member {userId: $userId})-[:OFFERS|LEARNED]->(rec)
          }
        WITH rec, count(DISTINCT mentor) AS availableMentors
        ORDER BY availableMentors DESC, rec.name ASC
        LIMIT $limit
        RETURN rec.skillId AS skillId,
               rec.name AS skillName,
               availableMentors
    """

    fallback_records, _, _ = await driver.execute_query(
        fallback_cypher,
        parameters_={"userId": user_id, "limit": safe_limit},
        database_="neo4j",
    )

    return [
        RecommendedSkillResponse(
            skillId=int(rec["skillId"]),
            skillName=str(rec["skillName"] or f"Skill #{rec['skillId']}"),
            similarPeersCount=0,
            availableMentorsCount=int(rec["availableMentors"] or 0),
            reason=(
                f"Compétence populaire : {int(rec['availableMentors'] or 0)} "
                f"mentor(s) actif(s) disponibles sur SkillSwap."
            ),
        )
        for rec in fallback_records
    ]


async def recommend_teachers_for_skill(
    driver,
    skill_id: int,
    limit: int = 5,
) -> List[RecommendedTeacherResponse]:
    safe_limit = max(1, min(limit, 50))

    cypher = """
        MATCH (t:Member)-[o:OFFERS]->(s:Skill {skillId: $skillId})
        OPTIONAL MATCH ()-[r:RATED]->(t)
        OPTIONAL MATCH (t)-[taught:TAUGHT]->(s)
        WITH t, s, o,
             coalesce(avg(r.score), 0.0) AS avgRating,
             count(DISTINCT taught) AS exchangesCount,
             CASE o.level
               WHEN 'EXPERT' THEN 3
               WHEN 'INTERMEDIATE' THEN 2
               ELSE 1
             END AS levelRank
        ORDER BY avgRating DESC, exchangesCount DESC, levelRank DESC, t.userId ASC
        LIMIT $limit
        RETURN t.userId AS userId,
               s.skillId AS skillId,
               s.name AS skillName,
               coalesce(o.level, 'INTERMEDIATE') AS level,
               avgRating,
               exchangesCount
    """

    records, _, _ = await driver.execute_query(
        cypher,
        parameters_={"skillId": skill_id, "limit": safe_limit},
        database_="neo4j",
    )

    return [
        RecommendedTeacherResponse(
            userId=str(rec["userId"]),
            skillId=int(rec["skillId"]),
            skillName=str(rec["skillName"] or f"Skill #{rec['skillId']}"),
            level=str(rec["level"] or "INTERMEDIATE"),
            averageRating=round(float(rec["avgRating"] or 0.0), 2),
            completedExchanges=int(rec["exchangesCount"] or 0),
        )
        for rec in records
    ]


async def get_graph_stats(driver) -> GraphStatsResponse:
    cypher = """
        OPTIONAL MATCH (m:Member)
        WITH count(DISTINCT m) AS totalMembers
        OPTIONAL MATCH (s:Skill)
        WITH totalMembers, count(DISTINCT s) AS totalSkills
        OPTIONAL MATCH ()-[o:OFFERS]->()
        WITH totalMembers, totalSkills, count(o) AS totalOffers
        OPTIONAL MATCH ()-[w:WANTS]->()
        WITH totalMembers, totalSkills, totalOffers, count(w) AS totalWants
        OPTIONAL MATCH ()-[l:LEARNED]->()
        WITH totalMembers, totalSkills, totalOffers, totalWants, count(l) AS totalLearned
        OPTIONAL MATCH ()-[r:RATED]->()
        RETURN totalMembers, totalSkills, totalOffers, totalWants, totalLearned, count(r) AS totalRated
    """

    records, _, _ = await driver.execute_query(cypher, database_="neo4j")
    if not records:
        return GraphStatsResponse(
            totalMembers=0,
            totalSkills=0,
            totalOffersRelations=0,
            totalWantsRelations=0,
            totalLearnedRelations=0,
            totalRatedRelations=0,
        )

    row = records[0]
    return GraphStatsResponse(
        totalMembers=int(row["totalMembers"] or 0),
        totalSkills=int(row["totalSkills"] or 0),
        totalOffersRelations=int(row["totalOffers"] or 0),
        totalWantsRelations=int(row["totalWants"] or 0),
        totalLearnedRelations=int(row["totalLearned"] or 0),
        totalRatedRelations=int(row["totalRated"] or 0),
    )
