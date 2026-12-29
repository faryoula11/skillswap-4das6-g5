"""Intégration credit-service (MS4, Molka) -> recommendation-service (MS7).

Quand un échange se termine, credit-service libère les crédits bloqués (escrow) vers l'enseignant
et publie l'événement ``credit.transferred`` sur l'exchange RabbitMQ ``skillswap.events``.

Ce module (ajouté sans modifier le code existant du MS7) :
  1. consomme ``credit.transferred`` (file ``recommendation.credit.queue``) ;
  2. crée dans Neo4j la relation ``(apprenant:Member)-[:PAID {exchangeId, amount}]->(enseignant:Member)`` ;
  3. expose ``GET /api/recommendations/teachers/most-active`` : les enseignants les plus sollicités,
     classés par crédits-temps gagnés (1 crédit = 1 heure enseignée).

Contrat JSON publié par credit-service (record Java ``CreditTransferredEvent``, sérialisé par Jackson) :
    { "eventId", "exchangeId", "fromUserId", "toUserId", "amount", "occurredAt" }
"""
import asyncio
import logging
from datetime import datetime, timezone
from typing import Any, List

from fastapi import APIRouter, Depends, Query, Request
from pydantic import BaseModel, ConfigDict, Field, ValidationError, field_validator

from app.security import AuthenticatedUser, get_current_user

log = logging.getLogger("recommendation.credit")

CREDIT_QUEUE = "recommendation.credit.queue"
CREDIT_ROUTING_KEY = "credit.transferred"


# =============================================================================
# 1. Contrat de l'événement credit.transferred
# =============================================================================

class CreditTransferredEvent(BaseModel):
    """Événement publié par credit-service quand les crédits d'un échange sont versés à l'enseignant."""
    model_config = ConfigDict(extra="ignore")

    eventId: str | None = None
    exchangeId: int = Field(gt=0)
    fromUserId: str = Field(min_length=1, description="Apprenant (payeur)")
    toUserId: str = Field(min_length=1, description="Enseignant (bénéficiaire)")
    amount: float = Field(gt=0, description="Crédits-temps transférés")
    occurredAt: datetime | None = None

    @field_validator("occurredAt", mode="before")
    @classmethod
    def accept_epoch_seconds(cls, value: Any) -> Any:
        # Jackson peut sérialiser un Instant en secondes depuis 1970 (ex. 1798500000.123) ou en ISO-8601
        if isinstance(value, (int, float)):
            return datetime.fromtimestamp(value, tz=timezone.utc)
        return value


class MostActiveTeacherResponse(BaseModel):
    userId: str = Field(description="Identifiant Keycloak (sub) de l'enseignant")
    creditsEarned: float = Field(description="Total des crédits-temps reçus (relations PAID)")
    paidExchanges: int = Field(description="Nombre d'échanges payés à cet enseignant")
    distinctLearners: int = Field(description="Nombre d'apprenants différents")


# =============================================================================
# 2. Mise à jour du graphe Neo4j
# =============================================================================

async def record_credit_transferred(driver, event: CreditTransferredEvent):
    """Crée la relation PAID (idempotente grâce au MERGE sur exchangeId)."""
    cypher = """
        MERGE (l:Member {userId: $fromUserId})
        MERGE (t:Member {userId: $toUserId})
        MERGE (l)-[p:PAID {exchangeId: $exchangeId}]->(t)
        ON CREATE SET p.amount = $amount,
                      p.paidAt = datetime($occurredAt)
    """
    occurred_at = event.occurredAt or datetime.now(timezone.utc)
    await driver.execute_query(
        cypher,
        parameters_={
            "fromUserId": event.fromUserId,
            "toUserId": event.toUserId,
            "exchangeId": event.exchangeId,
            "amount": float(event.amount),
            "occurredAt": occurred_at.isoformat(),
        },
        database_="neo4j",
    )


async def most_active_teachers(driver, limit: int = 5, exclude_user_id: str | None = None) -> List[MostActiveTeacherResponse]:
    safe_limit = max(1, min(limit, 50))
    cypher = """
        MATCH (l:Member)-[p:PAID]->(t:Member)
        WHERE $excludeUserId IS NULL OR t.userId <> $excludeUserId
        RETURN t.userId AS userId,
               sum(p.amount) AS creditsEarned,
               count(p) AS paidExchanges,
               count(DISTINCT l) AS distinctLearners
        ORDER BY creditsEarned DESC, paidExchanges DESC, userId ASC
        LIMIT $limit
    """
    records, _, _ = await driver.execute_query(
        cypher,
        parameters_={"limit": safe_limit, "excludeUserId": exclude_user_id},
        database_="neo4j",
    )
    return [
        MostActiveTeacherResponse(
            userId=rec["userId"],
            creditsEarned=round(float(rec["creditsEarned"] or 0), 2),
            paidExchanges=int(rec["paidExchanges"] or 0),
            distinctLearners=int(rec["distinctLearners"] or 0),
        )
        for rec in records
    ]


# =============================================================================
# 3. Consommateur RabbitMQ (même structure que les 4 consommateurs existants)
# =============================================================================

async def register_credit_consumer(channel, exchange, driver):
    """Déclare recommendation.credit.queue, la lie à credit.transferred et démarre la consommation."""
    credit_queue = await channel.declare_queue(CREDIT_QUEUE, durable=True)
    await credit_queue.bind(exchange, routing_key=CREDIT_ROUTING_KEY)
    processed_credit_ids: set[str] = set()

    async def handle_credit_message(message):
        async with message.process(requeue=True):
            try:
                event = CreditTransferredEvent.model_validate_json(message.body)
            except ValidationError:
                log.warning("Événement credit.transferred invalide")
                return

            if event.eventId and event.eventId in processed_credit_ids:
                log.info("Événement credit.transferred déjà traité : %s", event.eventId)
                return

            try:
                await record_credit_transferred(driver, event)
                if event.eventId:
                    processed_credit_ids.add(event.eventId)
                log.info(
                    "Neo4j mis à jour [credit.transferred] : %s -> %s, %s crédit(s), exchangeId=%s",
                    event.fromUserId,
                    event.toUserId,
                    event.amount,
                    event.exchangeId,
                )
            except Exception:
                log.exception("Erreur de traitement credit.transferred")
                await asyncio.sleep(2)
                raise

    await credit_queue.consume(handle_credit_message)
    log.info("Consommateur RabbitMQ actif : %s (%s)", CREDIT_QUEUE, CREDIT_ROUTING_KEY)


# =============================================================================
# 4. Endpoint REST
# =============================================================================

router = APIRouter()


@router.get(
    "/api/recommendations/teachers/most-active",
    response_model=List[MostActiveTeacherResponse],
    tags=["Recommandations (Graphe Neo4j)"],
    summary="Enseignants les plus sollicités (crédits-temps gagnés, via credit-service)",
)
async def get_most_active_teachers(
    request: Request,
    limit: int = Query(default=5, ge=1, le=50, description="Nombre maximum d'enseignants (1 à 50)"),
    current_user: AuthenticatedUser = Depends(get_current_user),
):
    return await most_active_teachers(
        request.app.state.neo4j_driver,
        limit,
        exclude_user_id=current_user.sub,
    )
