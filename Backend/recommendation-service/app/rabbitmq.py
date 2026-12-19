import os
import asyncio
import logging

import aio_pika
from pydantic import ValidationError

from app.events import (
    ExchangeCompletedEvent,
    UserSkillEvent
)

from app.graph_service import (
    record_exchange_completed,
    upsert_user_skill,
    remove_user_skill_relation
)


log = logging.getLogger("recommendation.rabbitmq")

EVENTS_EXCHANGE = "skillswap.events"

EXCHANGE_QUEUE = "recommendation.exchange.queue"
EXCHANGE_ROUTING_KEY = "exchange.completed"

USERSKILL_QUEUE = "recommendation.userskill.queue"
USERSKILL_ROUTING_KEY = "userskill.*"


async def start_exchange_consumer(driver):

    connection = await aio_pika.connect_robust(
        os.getenv(
            "RABBITMQ_URL",
            "amqp://guest:guest@localhost:5672/"
        )
    )

    try:
        channel = await connection.channel()

        await channel.set_qos(prefetch_count=1)

        exchange = await channel.declare_exchange(
            EVENTS_EXCHANGE,
            aio_pika.ExchangeType.TOPIC,
            durable=True
        )

        exchange_queue = await channel.declare_queue(
            EXCHANGE_QUEUE,
            durable=True
        )

        await exchange_queue.bind(
            exchange,
            routing_key=EXCHANGE_ROUTING_KEY
        )

        async def handle_exchange_message(message):

            async with message.process(requeue=True):

                try:
                    event = ExchangeCompletedEvent.model_validate_json(
                        message.body
                    )

                except ValidationError:
                    log.warning("Événement exchange.completed invalide")
                    return

                try:
                    await record_exchange_completed(driver, event)

                    print(
                        f"Neo4j mis à jour : "
                        f"exchangeId={event.exchangeId}"
                    )

                except Exception:
                    log.exception("Erreur de traitement exchange.completed")
                    await asyncio.sleep(2)
                    raise

        await exchange_queue.consume(handle_exchange_message)

        print(f"Consommateur RabbitMQ actif : {EXCHANGE_QUEUE}")


        userskill_queue = await channel.declare_queue(
            USERSKILL_QUEUE,
            durable=True
        )

        await userskill_queue.bind(
            exchange,
            routing_key=USERSKILL_ROUTING_KEY
        )

        processed_userskill_ids = set()

        async def handle_userskill_message(message):

            async with message.process(requeue=True):

                try:
                    event = UserSkillEvent.model_validate_json(
                        message.body
                    )

                except ValidationError:
                    log.warning("Événement userskill invalide")
                    return

                if (
                        event.eventId
                        and event.eventId in processed_userskill_ids
                ):
                    log.info(
                        "Événement déjà traité : %s",
                        event.eventId
                    )
                    return

                event_type = event.eventType.strip().lower()

                if event.type.upper() not in {"OFFERED", "WANTED"}:
                    log.warning("Type de compétence inconnu")
                    return

                try:
                    if event_type == "userskill.created":

                        await upsert_user_skill(driver, event)

                    elif event_type == "userskill.deleted":

                        await remove_user_skill_relation(
                            driver,
                            event
                        )

                    else:
                        log.warning("Type d'événement userskill inconnu")
                        return

                    if event.eventId:
                        processed_userskill_ids.add(event.eventId)

                    print(
                        f"Neo4j mis à jour : {event_type}, "
                        f"user={event.userId}, "
                        f"skill={event.skillId}"
                    )

                except Exception:
                    log.exception("Erreur de traitement userskill")
                    await asyncio.sleep(2)
                    raise

        await userskill_queue.consume(handle_userskill_message)

        print(f"Consommateur RabbitMQ actif : {USERSKILL_QUEUE}")

        return connection

    except Exception:
        await connection.close()
        raise