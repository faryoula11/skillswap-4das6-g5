import os
from dataclasses import dataclass
from typing import Set

import jwt
from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from jwt import InvalidTokenError, PyJWKClient

KEYCLOAK_ISSUER_URI = os.getenv(
    "KEYCLOAK_ISSUER_URI",
    "http://localhost:8180/realms/skillswap",
)
KEYCLOAK_JWK_SET_URI = os.getenv(
    "KEYCLOAK_JWK_SET_URI",
    f"{KEYCLOAK_ISSUER_URI}/protocol/openid-connect/certs",
)

bearer_scheme = HTTPBearer(auto_error=False)
_jwk_client: PyJWKClient | None = None


@dataclass(frozen=True)
class AuthenticatedUser:
    sub: str
    roles: Set[str]
    username: str | None = None


def _get_jwk_client() -> PyJWKClient:
    global _jwk_client
    if _jwk_client is None:
        _jwk_client = PyJWKClient(KEYCLOAK_JWK_SET_URI, cache_keys=True)
    return _jwk_client


def extract_keycloak_roles(payload: dict) -> Set[str]:
    """Extrait les rôles Keycloak depuis realm_access.roles et resource_access.<client>.roles."""
    roles: Set[str] = set()

    realm_access = payload.get("realm_access")
    if isinstance(realm_access, dict):
        for role in realm_access.get("roles", []) or []:
            if role:
                roles.add(str(role).strip().upper().removeprefix("ROLE_"))

    resource_access = payload.get("resource_access")
    if isinstance(resource_access, dict):
        for client_data in resource_access.values():
            if isinstance(client_data, dict):
                for role in client_data.get("roles", []) or []:
                    if role:
                        roles.add(str(role).strip().upper().removeprefix("ROLE_"))

    return roles


def decode_keycloak_jwt(token: str) -> AuthenticatedUser:
    try:
        signing_key = _get_jwk_client().get_signing_key_from_jwt(token)
        payload = jwt.decode(
            token,
            signing_key.key,
            algorithms=["RS256"],
            issuer=KEYCLOAK_ISSUER_URI,
            options={"verify_aud": False},
        )
    except InvalidTokenError as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Jeton JWT Keycloak invalide ou expiré : {exc}",
        ) from exc
    except Exception as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Impossible de valider le jeton JWT Keycloak : {exc}",
        ) from exc

    subject = payload.get("sub")
    if not subject:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Claim 'sub' absent du jeton JWT Keycloak.",
        )

    return AuthenticatedUser(
        sub=str(subject),
        roles=extract_keycloak_roles(payload),
        username=payload.get("preferred_username"),
    )


async def get_current_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
) -> AuthenticatedUser:
    if credentials is None or not credentials.credentials:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Un jeton JWT Keycloak valide (Bearer Token) est requis pour accéder à recommendation-service.",
        )
    return decode_keycloak_jwt(credentials.credentials)


async def require_admin(
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> AuthenticatedUser:
    if "ADMIN" not in current_user.roles:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Accès refusé : rôle ADMIN requis pour consulter les statistiques du graphe.",
        )
    return current_user
