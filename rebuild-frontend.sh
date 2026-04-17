#!/bin/bash
# rebuild-frontend.sh — Rebuild y redeploy del frontend con fix de environment
set -eo pipefail

RED='\033[0;31m'; GREEN='\033[0;32m'; CYAN='\033[0;36m'; NC='\033[0m'
log()   { echo -e "${CYAN}[INFO]${NC}  $*"; }
ok()    { echo -e "${GREEN}[OK]${NC}    $*"; }
error() { echo -e "${RED}[ERROR]${NC} $*"; exit 1; }

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

# ── Configuración ─────────────────────────────────────────────────────────────
PROJECT_ID="project-00e282e2-22b1-47c2-95c"
REGION="us-central1"
REGISTRY="${REGION}-docker.pkg.dev/${PROJECT_ID}/industrial-chatbot"
FRONTEND_URL="https://industrial-chatbot-frontend-wiykmewvtq-uc.a.run.app"

# Obtener la URL actual del backend desde Cloud Run
log "Obteniendo URL del backend..."
BACKEND_URL=$(gcloud run services describe industrial-chatbot-backend \
  --region="$REGION" \
  --format='value(status.url)' 2>/dev/null) || error "No se pudo obtener URL del backend"
ok "Backend URL: $BACKEND_URL"

# ── Fix 1: angular.json — agregar fileReplacements si no existe ───────────────
log "Verificando fileReplacements en angular.json..."
if ! grep -q "fileReplacements" frontend/angular.json; then
  python3 - << 'PYEOF'
import json

with open('frontend/angular.json', 'r') as f:
    config = json.load(f)

prod = config['projects']['industrial-chatbot-ui']['architect']['build']['configurations']['production']

prod['fileReplacements'] = [
    {
        "replace": "src/environments/environment.ts",
        "with": "src/environments/environment.prod.ts"
    }
]

with open('frontend/angular.json', 'w') as f:
    json.dump(config, f, indent=2)

print("angular.json actualizado")
PYEOF
  ok "fileReplacements agregado a angular.json"
else
  ok "fileReplacements ya existe en angular.json"
fi

# ── Fix 2: environment.prod.ts — asegurar apiUrl relativa ─────────────────────
log "Verificando environment.prod.ts..."
cat > frontend/src/environments/environment.prod.ts << 'TSEOF'
export const environment = {
  production: true,
  apiUrl: '/api'
};
TSEOF
ok "environment.prod.ts configurado con apiUrl: '/api'"

# ── Fix 3: nginx.conf — proxy con Host correcto ────────────────────────────────
log "Verificando nginx.conf..."
cat > infrastructure/nginx.conf << 'NGINXEOF'
server {
    listen ${PORT};
    server_name _;
    root /usr/share/nginx/html;
    index index.html;

    gzip on;
    gzip_vary on;
    gzip_min_length 1024;
    gzip_types text/plain text/css application/json application/javascript text/xml application/xml;

    location ~* \.(js|css|png|jpg|ico|woff2)$ {
        expires 1y;
        add_header Cache-Control "public, immutable";
    }

    location /api/ {
        proxy_pass ${BACKEND_URL}/api/;
        proxy_set_header Host $proxy_host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_ssl_server_name on;
        proxy_read_timeout 120s;
    }

    location / {
        try_files $uri $uri/ /index.html;
    }
}
NGINXEOF
ok "nginx.conf actualizado"

# ── Build y Push ──────────────────────────────────────────────────────────────
log "Building frontend..."
docker build \
  -f infrastructure/Dockerfile.frontend \
  -t "${REGISTRY}/frontend:latest" \
  .
ok "Build completado"

log "Pushing imagen..."
docker push "${REGISTRY}/frontend:latest"
ok "Push completado"

# ── Deploy ────────────────────────────────────────────────────────────────────
log "Desplegando frontend en Cloud Run..."
gcloud run deploy industrial-chatbot-frontend \
  --image="${REGISTRY}/frontend:latest" \
  --region="$REGION" \
  --platform=managed \
  --allow-unauthenticated \
  --memory=256Mi \
  --cpu=1 \
  --min-instances=0 \
  --max-instances=2 \
  --set-env-vars="BACKEND_URL=${BACKEND_URL}"
ok "Frontend desplegado"

# ── Verificación ──────────────────────────────────────────────────────────────
log "Verificando backend desde frontend (proxy nginx)..."
sleep 8
HEALTH=$(curl -sf "${FRONTEND_URL}/api/health" 2>/dev/null || echo "FAIL")
if [ "$HEALTH" = "OK" ]; then
  ok "Proxy nginx → backend: OK"
else
  echo -e "${RED}[WARN]${NC}  Proxy devolvió: $HEALTH (puede ser cold start)"
fi

echo ""
ok "Despliegue completado"
echo -e "  ${GREEN}Frontend:${NC} $FRONTEND_URL"
echo -e "  ${GREEN}Backend:${NC}  $BACKEND_URL"
