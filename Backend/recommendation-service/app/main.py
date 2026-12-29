import logging
import os
from contextlib import asynccontextmanager
from typing import List

from fastapi import Depends, FastAPI, Query, Request, status
from fastapi.openapi.utils import get_openapi
from fastapi.responses import JSONResponse
from neo4j.exceptions import Neo4jError, ServiceUnavailable

from app.database import create_driver
from app.eureka import EurekaRegistration
from app.graph_service import (
    get_graph_stats,
    recommend_skills_for_user,
    recommend_teachers_for_skill,
)
from app.rabbitmq import start_consumers
from app.schemas import (
    GraphStatsResponse,
    RecommendedSkillResponse,
    RecommendedTeacherResponse,
)
from app.security import (
    KEYCLOAK_ISSUER_URI,
    AuthenticatedUser,
    get_current_user,
    require_admin,
)

logging.basicConfig(level=logging.INFO)
log = logging.getLogger("recommendation.main")


@asynccontextmanager
async def lifespan(app: FastAPI):
    driver = create_driver()
    rabbit_connection = None
    eureka = EurekaRegistration()

    app.state.neo4j_driver = driver

    try:
        try:
            await driver.verify_connectivity()
            log.info("Connexion Neo4j réussie.")
        except Exception as exc:
            log.warning("Neo4j indisponible au démarrage (mode dégradé) : %s", exc)

        if os.getenv("RABBITMQ_ENABLED", "true").lower() == "true":
            try:
                rabbit_connection = await start_consumers(driver)
            except Exception as exc:
                log.warning("RabbitMQ indisponible au démarrage (consommateurs en attente) : %s", exc)

        await eureka.start()
        yield
    finally:
        await eureka.stop()
        if rabbit_connection is not None:
            await rabbit_connection.close()
        await driver.close()


app = FastAPI(
    title="SkillSwap - Recommendation Service API (MS7)",
    description=(
        "Service commun de recommandations basé sur FastAPI + Neo4j (Cypher), "
        "alimenté en asynchrone via RabbitMQ (skillswap.events) et sécurisé par Keycloak JWT."
    ),
    version="1.0.0",
    docs_url="/swagger-ui.html",
    openapi_url="/v3/api-docs",
    swagger_ui_init_oauth={
        "clientId": os.getenv("SWAGGER_OAUTH_CLIENT_ID", "skillswap-swagger"),
        "usePkceWithAuthorizationCodeGrant": True,
        "scopes": "openid",
    },
    lifespan=lifespan,
)


def custom_openapi():
    if app.openapi_schema:
        return app.openapi_schema

    schema = get_openapi(
        title=app.title,
        version=app.version,
        description=app.description,
        routes=app.routes,
    )
    schema["servers"] = [
        {"url": "http://localhost:8090", "description": "API Gateway SkillSwap"},
        {"url": "http://localhost:8087", "description": "Accès direct Recommendation Service"},
    ]
    components = schema.setdefault("components", {})
    security_schemes = components.setdefault("securitySchemes", {})
    security_schemes["bearerAuth"] = {
        "type": "http",
        "scheme": "bearer",
        "bearerFormat": "JWT",
        "description": "Jeton JWT Keycloak (Bearer Token)",
    }
    security_schemes["keycloak_oauth2"] = {
        "type": "oauth2",
        "description": "Authentification Keycloak OAuth2 (PKCE - client skillswap-swagger)",
        "flows": {
            "authorizationCode": {
                "authorizationUrl": f"{KEYCLOAK_ISSUER_URI}/protocol/openid-connect/auth",
                "tokenUrl": f"{KEYCLOAK_ISSUER_URI}/protocol/openid-connect/token",
                "scopes": {"openid": "OpenID Connect"},
            }
        },
    }
    schema["security"] = [{"bearerAuth": []}, {"keycloak_oauth2": ["openid"]}]
    app.openapi_schema = schema
    return app.openapi_schema


app.openapi = custom_openapi


def _neo4j_error_response(request: Request, exc: Exception) -> JSONResponse:
    return JSONResponse(
        status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
        media_type="application/problem+json",
        content={
            "status": 503,
            "title": "Base graphe Neo4j indisponible",
            "detail": f"Impossible de joindre Neo4j : {exc}",
            "instance": str(request.url.path),
        },
    )


@app.exception_handler(ServiceUnavailable)
async def handle_neo4j_unavailable(request: Request, exc: ServiceUnavailable):
    return _neo4j_error_response(request, exc)


@app.exception_handler(Neo4jError)
async def handle_neo4j_error(request: Request, exc: Neo4jError):
    return _neo4j_error_response(request, exc)


# =============================================================================
# Observabilité (Actuator-compatible pour Eureka & Monitoring)
# =============================================================================

@app.get("/actuator/health", tags=["Observabilité"])
async def health(request: Request):
    strict_neo4j = os.getenv("NEO4J_HEALTH_STRICT", "false").lower() == "true"
    try:
        await request.app.state.neo4j_driver.verify_connectivity()
        return {"status": "UP", "components": {"neo4j": {"status": "UP"}}}
    except Exception:
        if strict_neo4j:
            return JSONResponse(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                content={"status": "DOWN", "components": {"neo4j": {"status": "DOWN"}}},
            )
        return {"status": "UP", "components": {"neo4j": {"status": "DOWN"}}}


@app.get("/actuator/info", tags=["Observabilité"])
async def info():
    return {
        "app": {
            "name": "recommendation-service",
            "stack": "Python / FastAPI + Neo4j + RabbitMQ",
            "version": "1.0.0",
            "team": "4DAS6 - Groupe 5",
        }
    }


# =============================================================================
# Endpoints métier (Tableau 30 - Dossier Technique)
# =============================================================================

@app.get(
    "/api/recommendations/skills",
    response_model=List[RecommendedSkillResponse],
    tags=["Recommandations (Graphe Neo4j)"],
    summary="Recommander des compétences à apprendre",
)
async def get_recommended_skills(
    request: Request,
    userId: str | None = Query(
        default=None,
        description="Identifiant Keycloak du membre (utilise le claim sub du JWT si omis)",
    ),
    limit: int = Query(default=5, ge=1, le=50, description="Nombre maximum de recommandations (1 à 50)"),
    current_user: AuthenticatedUser = Depends(get_current_user),
):
    target_user_id = userId.strip() if userId and userId.strip() else current_user.sub
    return await recommend_skills_for_user(request.app.state.neo4j_driver, target_user_id, limit)


@app.get(
    "/api/recommendations/teachers",
    response_model=List[RecommendedTeacherResponse],
    tags=["Recommandations (Graphe Neo4j)"],
    summary="Recommander les meilleurs enseignants d'une compétence",
)
async def get_recommended_teachers(
    request: Request,
    skillId: int = Query(..., gt=0, description="Identifiant de la compétence recherchée"),
    limit: int = Query(default=5, ge=1, le=50, description="Nombre maximum d'enseignants (1 à 50)"),
    current_user: AuthenticatedUser = Depends(get_current_user),
):
    return await recommend_teachers_for_skill(
        request.app.state.neo4j_driver,
        skillId,
        limit,
        exclude_user_id=current_user.sub,
    )


@app.get(
    "/api/recommendations/stats",
    response_model=GraphStatsResponse,
    tags=["Recommandations (Graphe Neo4j)"],
    summary="Statistiques globales du graphe Neo4j (ADMIN)",
)
async def get_recommendations_stats(
    request: Request,
    _admin: AuthenticatedUser = Depends(require_admin),
):
    return await get_graph_stats(request.app.state.neo4j_driver)


# =============================================================================
# Intégration credit-service (Molka) : GET /api/recommendations/teachers/most-active
# =============================================================================
from app.credit_integration import router as credit_router  # noqa: E402

app.include_router(credit_router)
