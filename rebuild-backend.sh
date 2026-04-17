#!/bin/bash
# rebuild-backend.sh — Rebuild y redeploy solo del backend
set -eo pipefail

RED='\033[0;31m'; GREEN='\033[0;32m'; CYAN='\033[0;36m'; NC='\033[0m'
log()   { echo -e "${CYAN}[INFO]${NC}  $*"; }
ok()    { echo -e "${GREEN}[OK]${NC}    $*"; }
error() { echo -e "${RED}[ERROR]${NC} $*"; exit 1; }

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ENV_FILE="${SCRIPT_DIR}/.env"

# ── Cargar variables de entorno ───────────────────────────────────────────────
[ -f "$ENV_FILE" ] || error "No se encontró $ENV_FILE — créalo con: echo 'GEMINI_API_KEY=AIza...' > .env"

set -a
# shellcheck source=/dev/null
source "$ENV_FILE"
set +a

[ -n "${GEMINI_API_KEY:-}" ] || error "GEMINI_API_KEY no está definida en $ENV_FILE"
ok "Variables cargadas desde $ENV_FILE"

# ── Configuración ─────────────────────────────────────────────────────────────
PROJECT_ID="project-00e282e2-22b1-47c2-95c"
REGION="us-central1"
REGISTRY="${REGION}-docker.pkg.dev/${PROJECT_ID}/industrial-chatbot"
BACKEND_URL="https://industrial-chatbot-backend-wiykmewvtq-uc.a.run.app"
FRONTEND_URL="https://industrial-chatbot-frontend-wiykmewvtq-uc.a.run.app"
SA_EMAIL="industrial-chatbot-sa@${PROJECT_ID}.iam.gserviceaccount.com"
BUCKET_NAME="${PROJECT_ID}-industrial-knowledge"

log "Proyecto:  $PROJECT_ID"
log "Registry:  $REGISTRY"
log "Backend:   $BACKEND_URL"

# ── Build ─────────────────────────────────────────────────────────────────────
cd "$SCRIPT_DIR"

log "Building backend..."
docker build \
  -f infrastructure/Dockerfile.backend \
  -t "${REGISTRY}/backend:latest" \
  .
ok "Build completado"

log "Pushing imagen..."
docker push "${REGISTRY}/backend:latest"
ok "Push completado"

# ── Deploy ────────────────────────────────────────────────────────────────────
log "Desplegando backend en Cloud Run..."
gcloud run deploy industrial-chatbot-backend \
  --image="${REGISTRY}/backend:latest" \
  --region="$REGION" \
  --platform=managed \
  --service-account="$SA_EMAIL" \
  --allow-unauthenticated \
  --memory=1Gi \
  --cpu=1 \
  --min-instances=0 \
  --max-instances=3 \
  --timeout=300 \
  --set-env-vars="\
GCP_PROJECT_ID=${PROJECT_ID},\
GCP_LOCATION=${REGION},\
GCS_BUCKET_NAME=${BUCKET_NAME},\
EXCEL_FILENAME=industrial_knowledge.xlsx,\
FIRESTORE_COLLECTION=knowledge_entries,\
GEMINI_MODEL=gemini-1.5-flash,\
EMBEDDING_MODEL=text-embedding-004,\
TOP_K=3,\
CORS_ALLOWED_ORIGINS=${FRONTEND_URL},\
GEMINI_API_KEY=${GEMINI_API_KEY}"

ok "Backend desplegado"

# ── Verificación ──────────────────────────────────────────────────────────────
log "Esperando cold start..."
sleep 8

log "Health check..."
HEALTH=$(curl -sf "${BACKEND_URL}/api/health" 2>/dev/null || echo "FAIL")
[ "$HEALTH" = "OK" ] && ok "Health: OK" || echo -e "${RED}[WARN]${NC}  Health: $HEALTH"

log "Prueba de consulta..."
RESULT=$(curl -s -X POST "${BACKEND_URL}/api/query" \
  -H "Content-Type: application/json" \
  -d '{"question": "¿Por qué falla la bomba hidráulica?"}')

if echo "$RESULT" | grep -q '"answer"'; then
  ok "Query funcionando con LLM"
  echo "$RESULT" | python3 -c "import sys,json; d=json.load(sys.stdin); print(d['answer'][:300])" 2>/dev/null
else
  echo "Respuesta: $RESULT"
fi

echo ""
ok "Listo — abre el frontend: $FRONTEND_URL"
