import asyncio
import logging
import os
import socket

import httpx

log = logging.getLogger("recommendation.eureka")

APP_NAME = os.getenv("EUREKA_APP_NAME", "RECOMMENDATION-SERVICE").upper()
EUREKA_SERVER_URL = os.getenv("EUREKA_URI", "http://localhost:8761/eureka").rstrip("/")
SERVICE_PORT = int(os.getenv("PORT", "8087"))
SERVICE_HOST = os.getenv("EUREKA_INSTANCE_HOST", "localhost")
HEARTBEAT_INTERVAL_SEC = int(os.getenv("EUREKA_HEARTBEAT_INTERVAL", "30"))


def _resolve_ip() -> str:
    try:
        return socket.gethostbyname(socket.gethostname())
    except Exception:
        return "127.0.0.1"


class EurekaRegistration:
    """Client Eureka REST léger (asyncio + httpx) pour enregistrer FastAPI auprès d'Eureka & ApiGatewayE."""

    def __init__(self) -> None:
        self.ip_addr = os.getenv("EUREKA_INSTANCE_IP", _resolve_ip())
        self.instance_id = f"{self.ip_addr}:{APP_NAME.lower()}:{SERVICE_PORT}"
        self._task: asyncio.Task | None = None
        self._registered = False

    def _payload(self) -> dict:
        base_url = f"http://{SERVICE_HOST}:{SERVICE_PORT}"
        return {
            "instance": {
                "instanceId": self.instance_id,
                "hostName": SERVICE_HOST,
                "app": APP_NAME,
                "ipAddr": self.ip_addr,
                "status": "UP",
                "overriddenStatus": "UNKNOWN",
                "port": {"$": SERVICE_PORT, "@enabled": "true"},
                "securePort": {"$": 443, "@enabled": "false"},
                "countryId": 1,
                "dataCenterInfo": {
                    "@class": "com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo",
                    "name": "MyOwn",
                },
                "homePageUrl": f"{base_url}/",
                "statusPageUrl": f"{base_url}/actuator/info",
                "healthCheckUrl": f"{base_url}/actuator/health",
                "vipAddress": APP_NAME.lower(),
                "secureVipAddress": APP_NAME.lower(),
                "leaseInfo": {
                    "renewalIntervalInSecs": HEARTBEAT_INTERVAL_SEC,
                    "durationInSecs": HEARTBEAT_INTERVAL_SEC * 3,
                },
            }
        }

    async def start(self) -> None:
        if os.getenv("EUREKA_ENABLED", "true").lower() != "true":
            log.info("Enregistrement Eureka désactivé (EUREKA_ENABLED=false).")
            return
        await self._register()
        self._task = asyncio.create_task(self._heartbeat_loop())

    async def _register(self) -> None:
        url = f"{EUREKA_SERVER_URL}/apps/{APP_NAME}"
        try:
            async with httpx.AsyncClient(timeout=5.0) as client:
                resp = await client.post(url, json=self._payload())
                if resp.status_code in (200, 204):
                    self._registered = True
                    log.info("Enregistré dans Eureka : %s (%s)", APP_NAME, self.instance_id)
                else:
                    log.warning("Échec enregistrement Eureka (%s) : %s", resp.status_code, resp.text)
        except Exception as exc:
            log.warning("Eureka indisponible au démarrage (%s) : nouvelle tentative en arrière-plan.", exc)

    async def _heartbeat_loop(self) -> None:
        url = f"{EUREKA_SERVER_URL}/apps/{APP_NAME}/{self.instance_id}"
        while True:
            await asyncio.sleep(HEARTBEAT_INTERVAL_SEC)
            try:
                async with httpx.AsyncClient(timeout=5.0) as client:
                    resp = await client.put(url)
                    if resp.status_code == 404:
                        await self._register()
            except Exception as exc:
                log.debug("Heartbeat Eureka échoué : %s", exc)

    async def stop(self) -> None:
        if self._task is not None:
            self._task.cancel()
            try:
                await self._task
            except asyncio.CancelledError:
                pass
        if not self._registered:
            return
        url = f"{EUREKA_SERVER_URL}/apps/{APP_NAME}/{self.instance_id}"
        try:
            async with httpx.AsyncClient(timeout=3.0) as client:
                await client.delete(url)
                log.info("Désenregistré d'Eureka : %s", self.instance_id)
        except Exception:
            pass
