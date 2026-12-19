import os
from neo4j import AsyncGraphDatabase


def create_driver():

    uri = os.getenv("NEO4J_URI", "bolt://localhost:7687")
    username = os.getenv("NEO4J_USERNAME", "neo4j")
    password = os.environ["NEO4J_PASSWORD"]

    return AsyncGraphDatabase.driver(
        uri,
        auth=(username, password)
    )