import os
from neo4j import AsyncGraphDatabase


def create_driver():
    """Crée le driver Neo4j asynchrone depuis les variables d'environnement."""
    uri = os.getenv("NEO4J_URI", "bolt://localhost:7687")
    username = os.getenv("NEO4J_USERNAME", "neo4j")
    password = os.getenv("NEO4J_PASSWORD", "skillswap123")

    return AsyncGraphDatabase.driver(
        uri,
        auth=(username, password),
    )
