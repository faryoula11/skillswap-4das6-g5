from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse

from app.database import create_driver
from app.rabbitmq import start_exchange_consumer


@asynccontextmanager
async def lifespan(app: FastAPI):

    driver = create_driver()
    rabbit_connection = None

    try:
        await driver.verify_connectivity()

        app.state.neo4j_driver = driver

        print("Connexion Neo4j réussie")

        rabbit_connection = await start_exchange_consumer(driver)

        yield

    finally:
        if rabbit_connection is not None:
            await rabbit_connection.close()

        await driver.close()


# Initialisation de FastAPI
app = FastAPI(
    title="SkillSwap Recommendation Service",
    description="Microservice de recommandation basé sur Neo4j",
    version="1.0.0",
    docs_url="/swagger-ui.html",
    openapi_url="/v3/api-docs",
    lifespan=lifespan
)


@app.get("/actuator/health")
async def health(request: Request):

    try:
        await request.app.state.neo4j_driver.verify_connectivity()

        return {
            "status": "UP",
            "neo4j": "UP"
        }

    except Exception:
        return JSONResponse(
            status_code=503,
            content={
                "status": "DOWN",
                "neo4j": "DOWN"
            }
        )