# Déploiement Cloud Docker — `skill-service` (KillerCoda & AWS EC2)

Ce dossier permet de déployer `skill-service` (avec sa base MySQL 8.4 + Prometheus + Grafana) en **moins de 2 minutes** sur une machine cloud gratuite (**KillerCoda**) ou sur **AWS EC2**.

---

## Option 1 — Démo live gratuite sur KillerCoda (2 minutes, sans carte bancaire)

1. Ouvre le playground Ubuntu Cloud sur **KillerCoda** :
   https://killercoda.com/playgrounds/scenario/ubuntu
2. Copie-colle cette commande unique dans le terminal KillerCoda :

```bash
git clone -b integration-feriel-molka-amal-emna https://github.com/faryoula11/skillswap-4das6-g5.git && cd skillswap-4das6-g5 && bash Backend/skill-service/deploy/cloud/deploy-killercoda.sh
```

3. Une fois le message **`DÉPLOIEMENT CLOUD RÉUSSI !`** affiché, ouvre l'accès public HTTPS via le menu **☰ (haut droite) → Traffic / Ports** de KillerCoda :
   - Port **`8082`** → ajoute `/swagger-ui.html` à l'URL générée (documentation OpenAPI + Bearer JWT en direct dans le cloud !) ou `/api/skills`.
   - Port **`3000`** → **Grafana** (`admin` / `admin`) avec le dashboard **SkillSwap — Skill Service Monitoring** pré-chargé.
   - Port **`9090`** → **Prometheus** (`/targets` montrant `skill-service = UP`).

> **Astuce soutenance Kubernetes sur KillerCoda** : sur https://killercoda.com/playgrounds/scenario/kubernetes, tu peux aussi démontrer les manifestes `Backend/skill-service/k8s/` (2 replicas + load balancing + self-healing) directement dans un vrai cluster K8s cloud gratuit !

---

## Option 2 — Déploiement sur AWS EC2 (Ubuntu 22.04 / 24.04 LTS)

1. Crée une instance EC2 (`t3.small` recommandé, AMI Ubuntu 24.04) avec un **Security Group** autorisant les ports TCP entrants : `22`, `8082`, `3000`, `9090`.
2. Connecte-toi en SSH (`ssh -i key.pem ubuntu@<EC2_PUBLIC_IP>`) et lance :

```bash
curl -fsSL https://raw.githubusercontent.com/faryoula11/skillswap-4das6-g5/integration-feriel-molka-amal-emna/Backend/skill-service/deploy/cloud/deploy-aws-ec2.sh | bash
```

3. Accède à ton microservice déployé sur AWS :
   - `http://<EC2_PUBLIC_IP>:8082/swagger-ui.html`
   - `http://<EC2_PUBLIC_IP>:3000` (Grafana `admin`/`admin`)
   - `http://<EC2_PUBLIC_IP>:9090/targets` (Prometheus)
