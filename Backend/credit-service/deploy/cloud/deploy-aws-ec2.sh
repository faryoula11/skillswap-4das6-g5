#!/usr/bin/env bash
# ==============================================================================
# Déploiement de credit-service (MS4) sur une VM AWS EC2 neuve.
# AMI : Ubuntu 22.04/24.04 ou Amazon Linux 2023 — type conseillé : t3.small (2 Go RAM).
# Groupe de sécurité : ouvrir les ports 22, 8084, 3000 et 9090.
#
# Sur la VM (connexion SSH) :
#   curl -fsSL https://raw.githubusercontent.com/faryoula11/skillswap-4das6-g5/integration-feriel-molka-amal-emna/Backend/credit-service/deploy/cloud/deploy-aws-ec2.sh | bash
# ou, si le dépôt est déjà cloné :
#   bash Backend/credit-service/deploy/cloud/deploy-aws-ec2.sh
# ==============================================================================
set -euo pipefail

REPO="https://github.com/faryoula11/skillswap-4das6-g5.git"
BRANCH="integration-feriel-molka-amal-emna"

echo "=== [1/3] Installation de Docker (si absent) ==="
if ! command -v docker >/dev/null 2>&1; then
  if command -v apt-get >/dev/null 2>&1; then
    sudo apt-get update -y
    sudo apt-get install -y ca-certificates curl git
    curl -fsSL https://get.docker.com | sudo sh
  elif command -v dnf >/dev/null 2>&1; then
    sudo dnf install -y docker git
    sudo mkdir -p /usr/local/lib/docker/cli-plugins
    sudo curl -fsSL "https://github.com/docker/compose/releases/latest/download/docker-compose-linux-$(uname -m)" \
      -o /usr/local/lib/docker/cli-plugins/docker-compose
    sudo chmod +x /usr/local/lib/docker/cli-plugins/docker-compose
  fi
  sudo systemctl enable --now docker
fi
# Petite VM : ajouter 2 Go de swap pour que la compilation Maven ne manque pas de mémoire
if [ "$(free -m | awk '/Mem:/ {print $2}')" -lt 3000 ] && ! swapon --show | grep -q swapfile; then
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
fi

echo "=== [2/3] Récupération du code ==="
if [ ! -f Backend/credit-service/deploy/cloud/docker-compose.cloud.yml ]; then
  if [ ! -d skillswap-4das6-g5 ]; then
    git clone -b "$BRANCH" "$REPO"
  fi
  cd skillswap-4das6-g5
fi

echo "=== [3/3] Lancement + tests de fumée ==="
# sudo : l'utilisateur ec2-user / ubuntu n'est pas encore dans le groupe docker
sudo -E bash Backend/credit-service/deploy/cloud/deploy-killercoda.sh

PUBLIC_IP=$(curl -fsS --max-time 2 http://checkip.amazonaws.com 2>/dev/null || echo "<IP-publique>")
echo ""
echo "Swagger    : http://${PUBLIC_IP}:8084/swagger-ui.html"
echo "Grafana    : http://${PUBLIC_IP}:3000  (admin / admin)"
echo "Prometheus : http://${PUBLIC_IP}:9090/targets"
