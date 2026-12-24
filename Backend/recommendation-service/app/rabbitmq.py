import asyncio
import logging
import os

import aio_pika
from pydantic import ValidationError

from app.events import (
    CertificateEvent,
    ExchangeCompletedEvent,
    ForumTopicCreatedEvent,
    ReviewCreatedEvent,
    UserSkillEvent,
)
from app.graph_service import (
    record_certificate_issued,
    record_exchange_completed,
    record_forum_topic_created,
    record_review_created,
    remove_certificate,
    remove_user_skill_relation,
    upsert_user_skill,
)

log = logging.getLogger("recommendation.rabbitmq")

EVENTS_EXCHANGE = "skillswap.events"

EXCHANGE_QUEUE = "recommendation.exchange.queue"
EXCHANGE_ROUTING_KEY = "exchange.completed"

USERSKILL_QUEUE = "recommendation.userskill.queue"
USERSKILL_ROUTING_KEY = "userskill.*"

REVIEW_QUEUE = "recommendation.review.queue"
REVIEW_ROUTING_KEY = "review.created"

FORUM_QUEUE = "recommendation.forum.queue"
FORUM_ROUTING_KEY = "forum.topic.created"

CERTIFICATE_QUEUE = "recommendation.certificate.queue"
CERTIFICATE_ISSUED_KEY = "certificate.issued"
CERTIFICATE_REVOKED_KEY = "certificate.revoked"


async def start_consumers(driver):
    """Démarre les 5 consommateurs RabbitMQ (exchange.completed, userskill.*, review.created, forum.topic.created, certificate.*)."""
    connection = await aio_pika.connect_robust(
        os.getenv("RABBITMQ_URL", "amqp://guest:guest@localhost:5672/")
    )

    try:
        channel = await connection.channel()
        await channel.set_qos(prefetch_count=1)

        exchange = await channel.declare_exchange(
            EVENTS_EXCHANGE,
            aio_pika.ExchangeType.TOPIC,
            durable=True,
        )

        # -----------------------------------------------------------------
        # 1. Consommateur Feryel : exchange.completed -> LEARNED / TAUGHT
        # -----------------------------------------------------------------
        exchange_queue = await channel.declare_queue(EXCHANGE_QUEUE, durable=True)
        await exchange_queue.bind(exchange, routing_key=EXCHANGE_ROUTING_KEY)
        processed_exchange_ids: set[str] = set()

        async def handle_exchange_message(message):
            async with message.process(requeue=True):
                try:
                    event = ExchangeCompletedEvent.model_validate_json(message.body)
                except ValidationError:
                    log.warning("Événement exchange.completed invalide")
                    return

                if event.eventId and event.eventId in processed_exchange_ids:
                    log.info("Événement exchange.completed déjà traité : %s", event.eventId)
                    return

                try:
                    await record_exchange_completed(driver, event)
                    if event.eventId:
                        processed_exchange_ids.add(event.eventId)
                    log.info("Neo4j mis à jour [exchange.completed] : exchangeId=%s", event.exchangeId)
                except Exception:
                    log.exception("Erreur de traitement exchange.completed")
                    await asyncio.sleep(2)
                    raise

        await exchange_queue.consume(handle_exchange_message)
        log.info("Consommateur RabbitMQ actif : %s (%s)", EXCHANGE_QUEUE, EXCHANGE_ROUTING_KEY)

        # -----------------------------------------------------------------
        # 2. Consommateur Amal : userskill.* -> OFFERS / WANTS
        # -----------------------------------------------------------------
        userskill_queue = await channel.declare_queue(USERSKILL_QUEUE, durable=True)
        await userskill_queue.bind(exchange, routing_key=USERSKILL_ROUTING_KEY)
        processed_userskill_ids: set[str] = set()

        async def handle_userskill_message(message):
            async with message.process(requeue=True):
                try:
                    event = UserSkillEvent.model_validate_json(message.body)
                except ValidationError:
                    log.warning("Événement userskill invalide")
                    return

                if event.eventId and event.eventId in processed_userskill_ids:
                    log.info("Événement userskill déjà traité : %s", event.eventId)
                    return

                event_type = event.eventType.strip().lower()
                if event.type.upper() not in {"OFFERED", "WANTED"}:
                    log.warning("Type de compétence inconnu : %s", event.type)
                    return

                try:
                    if event_type == "userskill.created":
                        await upsert_user_skill(driver, event)
                    elif event_type == "userskill.deleted":
                        await remove_user_skill_relation(driver, event)
                    else:
                        log.warning("Type d'événement userskill inconnu : %s", event.eventType)
                        return

                    if event.eventId:
                        processed_userskill_ids.add(event.eventId)
                    log.info(
                        "Neo4j mis à jour [%s] : user=%s, skill=%s",
                        event_type,
                        event.userId,
                        event.skillId,
                    )
                except Exception:
                    log.exception("Erreur de traitement userskill")
                    await asyncio.sleep(2)
                    raise

        await userskill_queue.consume(handle_userskill_message)
        log.info("Consommateur RabbitMQ actif : %s (%s)", USERSKILL_QUEUE, USERSKILL_ROUTING_KEY)

        # -----------------------------------------------------------------
        # 3. Consommateur Malek : review.created -> RATED
        # -----------------------------------------------------------------
        review_queue = await channel.declare_queue(REVIEW_QUEUE, durable=True)
        await review_queue.bind(exchange, routing_key=REVIEW_ROUTING_KEY)
        processed_review_ids: set[str] = set()

        async def handle_review_message(message):
            async with message.process(requeue=True):
                try:
                    event = ReviewCreatedEvent.model_validate_json(message.body)
                except ValidationError:
                    log.warning("Événement review.created invalide")
                    return

                if event.eventId and event.eventId in processed_review_ids:
                    log.info("Événement review.created déjà traité : %s", event.eventId)
                    return

                try:
                    await record_review_created(driver, event)
                    if event.eventId:
                        processed_review_ids.add(event.eventId)
                    log.info(
                        "Neo4j mis à jour [review.created] : reviewedId=%s, rating=%s",
                        event.reviewedId,
                        event.rating,
                    )
                except Exception:
                    log.exception("Erreur de traitement review.created")
                    await asyncio.sleep(2)
                    raise

        await review_queue.consume(handle_review_message)
        log.info("Consommateur RabbitMQ actif : %s (%s)", REVIEW_QUEUE, REVIEW_ROUTING_KEY)

        # -----------------------------------------------------------------
        # 4. Consommateur Wiem : forum.topic.created -> ASKED_ABOUT
        # -----------------------------------------------------------------
        forum_queue = await channel.declare_queue(FORUM_QUEUE, durable=True)
        await forum_queue.bind(exchange, routing_key=FORUM_ROUTING_KEY)
        processed_forum_ids: set[str] = set()

        async def handle_forum_message(message):
            async with message.process(requeue=True):
                try:
                    event = ForumTopicCreatedEvent.model_validate_json(message.body)
                except ValidationError:
                    log.warning("Événement forum.topic.created invalide")
                    return

                if event.eventId and event.eventId in processed_forum_ids:
                    log.info("Événement forum.topic.created déjà traité : %s", event.eventId)
                    return

                try:
                    await record_forum_topic_created(driver, event)
                    if event.eventId:
                        processed_forum_ids.add(event.eventId)
                    log.info(
                        "Neo4j mis à jour [forum.topic.created] : author=%s, skill=%s, topic=%s",
                        event.authorId,
                        event.skillId,
                        event.topicId,
                    )
                except Exception:
                    log.exception("Erreur de traitement forum.topic.created")
                    await asyncio.sleep(2)
                    raise

        await forum_queue.consume(handle_forum_message)
        log.info("Consommateur RabbitMQ actif : %s (%s)", FORUM_QUEUE, FORUM_ROUTING_KEY)

        # -----------------------------------------------------------------
        # 5. Consommateur Emna : certificate.issued / certificate.revoked -> CERTIFIED_IN
        #    Une seule queue pour les deux clés : la révocation est traitée après la délivrance.
        # -----------------------------------------------------------------
        certificate_queue = await channel.declare_queue(CERTIFICATE_QUEUE, durable=True)
        await certificate_queue.bind(exchange, routing_key=CERTIFICATE_ISSUED_KEY)
        await certificate_queue.bind(exchange, routing_key=CERTIFICATE_REVOKED_KEY)
        processed_certificate_ids: set[str] = set()

        async def handle_certificate_message(message):
            async with message.process(requeue=True):
                try:
                    event = CertificateEvent.model_validate_json(message.body)
                except ValidationError:
                    log.warning("Événement %s invalide", message.routing_key)
                    return

                if event.eventId and event.eventId in processed_certificate_ids:
                    log.info("Événement %s déjà traité : %s", message.routing_key, event.eventId)
                    return

                try:
                    if message.routing_key == CERTIFICATE_ISSUED_KEY:
                        await record_certificate_issued(driver, event)
                    else:
                        await remove_certificate(driver, event)

                    if event.eventId:
                        processed_certificate_ids.add(event.eventId)
                    log.info(
                        "Neo4j mis à jour [%s] : certificat=%s, skill=%s",
                        message.routing_key,
                        event.certificateCode,
                        event.skillId,
                    )
                except Exception:
                    log.exception("Erreur de traitement %s", message.routing_key)
                    await asyncio.sleep(2)
                    raise

        await certificate_queue.consume(handle_certificate_message)
        log.info(
            "Consommateur RabbitMQ actif : %s (%s, %s)",
            CERTIFICATE_QUEUE,
            CERTIFICATE_ISSUED_KEY,
            CERTIFICATE_REVOKED_KEY,
        )

        return connection

    except Exception:
        await connection.close()
        raise


# Alias rétrocompatible avec l'ancien nom de fonction
start_exchange_consumer = start_consumers
