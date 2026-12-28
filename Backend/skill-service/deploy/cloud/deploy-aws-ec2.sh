#!/usr/bin/env bash
# ==============================================================================
# Script User-Data / Bootstrap AWS EC2 (Ubuntu 22.04 / 24.04 LTS)
# Installe Docker + Compose, clone le projet et lance la stack skill-service.
# Ports Security Group à ouvrir (Inbound TCP) : 22, 8082, 3000, 9090
# ==============================================================================
set -euo pipefail

REPO_URL="${REPO_URL:-https://github.com/faryoula11/skillswap-4das6-g5.git}"
BRANCH="${BRANCH:-integration-feriel-molka-amal-emna}"
APP_DIR="/opt/skillswap"

echo "=== [1/3] Installation Docker Engine & Compose plugin (Ubuntu EC2) ==="
sudo apt-get update -y
sudo apt-get install -y ca-certificates curl git gnupg
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER" || true
fi

echo "=== [2/3] Récupération du dépôt SkillSwap ($BRANCH) ==="
if [ -d "$APP_DIR/.git" ]; then
  cd "$APP_DIR"
  git fetch origin "$BRANCH"
  git checkout "$BRANCH"
  git pull --ff-only origin "$BRANCH"
else
  sudo mkdir -p "$APP_DIR"
  sudo chown -R "$USER":"$USER" "$APP_DIR"
  git clone -b "$BRANCH" "$REPO_URL" "$APP_DIR"
  cd "$APP_DIR"
fi

echo "=== [3/3] Lancement de la stack Cloud ==="
bash Backend/skill-service/deploy/cloud/deploy-killercoda.sh

PUBLIC_IP=$(curl -fsS --max-time 2 http://169.254.169.254/latest/meta-data/public-ipv4 2>/dev/null || echo "<EC2_PUBLIC_IP>")
echo "Accès AWS EC2 :"
echo "  - Swagger UI : http://${PUBLIC_IP}:8082/swagger-ui.html"
echo "  - Grafana    : http://${PUBLIC_IP}:3000 (admin / admin)"
echo "  - Prometheus : http://${PUBLIC_IP}:9090/targets"
