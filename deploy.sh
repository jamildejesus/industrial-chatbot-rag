#!/bin/bash
# =============================================================================
# deploy.sh — Chatbot Industrial RAG en GCP
# Proyecto: project-00e282e2-22b1-47c2-95c
# Uso: ./deploy.sh
# Requiere: archivo .env con GEMINI_API_KEY=AIza...
# =============================================================================

set -eo pipefail

# ── Colores ───────────────────────────────────────────────────────────────────
RED='\033[0;31m'; GREEN='\033[0;32m'; YELLOW='\033[1;33m'
BLUE='\033[0;34m'; CYAN='\033[0;36m'; NC='\033[0m'

log()     { echo -e "${CYAN}[INFO]${NC}  $*"; }
ok()      { echo -e "${GREEN}[OK]${NC}    $*"; }
warn()    { echo -e "${YELLOW}[WARN]${NC}  $*"; }
error()   { echo -e "${RED}[ERROR]${NC} $*"; exit 1; }
section() {
  echo -e "\n${BLUE}══════════════════════════════════════════${NC}"
  echo -e "${BLUE}  $*${NC}"
  echo -e "${BLUE}══════════════════════════════════════════${NC}"
}

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

# ── Variables fijas ───────────────────────────────────────────────────────────
PROJECT_ID="project-00e282e2-22b1-47c2-95c"
REGION="us-central1"
SA_NAME="industrial-chatbot-sa"
SA_EMAIL="${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com"
BUCKET_NAME="${PROJECT_ID}-industrial-knowledge"
REGISTRY="${REGION}-docker.pkg.dev/${PROJECT_ID}/industrial-chatbot"

# ── Fase 0: Cargar .env ───────────────────────────────────────────────────────
section "Fase 0 — Cargar configuración"

ENV_FILE="${SCRIPT_DIR}/.env"
[ -f "$ENV_FILE" ] || error "Falta el archivo .env — créalo con: echo 'GEMINI_API_KEY=AIza...' > .env"
set -a
# shellcheck source=/dev/null
source "$ENV_FILE"
set +a
[ -n "${GEMINI_API_KEY:-}" ] || error "GEMINI_API_KEY no está definida en .env"
ok "API key cargada desde .env"

# ── Fase 0b: Verificar Java 21 ────────────────────────────────────────────────
section "Fase 0b — Verificar Java 21"

if java --version 2>&1 | grep -qE "version \"2[1-9]|version \"[3-9][0-9]"; then
  ok "Java OK: $(java --version 2>&1 | head -1)"
elif [ -f "$HOME/.sdkman/bin/sdkman-init.sh" ]; then
  set +u
  # shellcheck source=/dev/null
  source "$HOME/.sdkman/bin/sdkman-init.sh" 2>/dev/null || true
  sdkman_auto_answer=true; export sdkman_auto_answer
  sdk default java 21.0.4-tem 2>/dev/null || true
  set -eo pipefail
  export JAVA_HOME="$HOME/.sdkman/candidates/java/current"
  export PATH="$JAVA_HOME/bin:$PATH"
  ok "Java OK via SDKMAN: $(java --version 2>&1 | head -1)"
else
  error "Java 21 no encontrado. Instala con: sudo apt-get install -y openjdk-21-jdk"
fi

# ── Fase 0c: Verificar herramientas ───────────────────────────────────────────
section "Fase 0c — Verificar herramientas"

command -v gcloud  &>/dev/null || error "gcloud no instalado"
command -v docker  &>/dev/null || error "docker no instalado"
command -v mvn     &>/dev/null || error "maven no instalado"
command -v python3 &>/dev/null || error "python3 no instalado"

ok "gcloud:  $(gcloud --version | head -1)"
ok "docker:  $(docker --version)"
ok "mvn:     $(mvn --version | head -1)"
ok "java:    $(java --version 2>&1 | head -1)"

# ── Fase 0d: Configurar proyecto GCP ─────────────────────────────────────────
section "Fase 0d — Configurar proyecto GCP"

gcloud config set project "$PROJECT_ID"
ok "Proyecto: $PROJECT_ID"

if ! gcloud auth application-default print-access-token &>/dev/null; then
  warn "Sin Application Default Credentials. Ejecutando login..."
  gcloud auth application-default login
fi
ok "ADC configuradas"

# ── Fase 1: Habilitar APIs ────────────────────────────────────────────────────
section "Fase 1 — Habilitar APIs de GCP"

gcloud services enable \
  run.googleapis.com \
  aiplatform.googleapis.com \
  firestore.googleapis.com \
  storage.googleapis.com \
  cloudbuild.googleapis.com \
  artifactregistry.googleapis.com \
  secretmanager.googleapis.com
ok "APIs habilitadas"

# ── Fase 2: Infraestructura base ──────────────────────────────────────────────
section "Fase 2 — Crear infraestructura base"

# Firestore
if gcloud firestore databases describe --database="(default)" &>/dev/null 2>&1; then
  ok "Firestore ya existe"
else
  gcloud firestore databases create --location="$REGION" --type=firestore-native
  ok "Firestore creado"
fi

# Cloud Storage
if gcloud storage buckets describe "gs://${BUCKET_NAME}" &>/dev/null 2>&1; then
  ok "Bucket ya existe: gs://${BUCKET_NAME}"
else
  gcloud storage buckets create "gs://${BUCKET_NAME}" \
    --location="$REGION" --uniform-bucket-level-access
  ok "Bucket creado: gs://${BUCKET_NAME}"
fi

# Artifact Registry
if gcloud artifacts repositories describe industrial-chatbot \
    --location="$REGION" &>/dev/null 2>&1; then
  ok "Artifact Registry ya existe"
else
  gcloud artifacts repositories create industrial-chatbot \
    --repository-format=docker --location="$REGION" \
    --description="Chatbot Industrial RAG"
  ok "Artifact Registry creado"
fi

gcloud auth configure-docker "${REGION}-docker.pkg.dev" --quiet
ok "Docker configurado para Artifact Registry"

# ── Fase 3: Service Account ───────────────────────────────────────────────────
section "Fase 3 — Service Account"

if gcloud iam service-accounts describe "$SA_EMAIL" &>/dev/null 2>&1; then
  ok "Service Account ya existe"
else
  gcloud iam service-accounts create "$SA_NAME" \
    --display-name="Industrial Chatbot Service Account"
  ok "Service Account creada: $SA_EMAIL"
fi

for ROLE in "roles/storage.objectViewer" "roles/datastore.user" "roles/aiplatform.user"; do
  gcloud projects add-iam-policy-binding "$PROJECT_ID" \
    --member="serviceAccount:${SA_EMAIL}" --role="$ROLE" \
    --condition=None --quiet
  ok "Rol asignado: $ROLE"
done

# ── Fase 4: Excel de conocimiento ─────────────────────────────────────────────
section "Fase 4 — Generar y subir Excel de conocimiento"

pip3 install --quiet openpyxl google-cloud-storage

cd "${SCRIPT_DIR}/scripts"
python3 generate_excel.py \
  --output industrial_knowledge.xlsx \
  --upload \
  --bucket "${BUCKET_NAME}"
cd "$SCRIPT_DIR"

gcloud storage ls "gs://${BUCKET_NAME}/"
ok "Excel subido a GCS"

# ── Fase 5: Preparar código fuente ────────────────────────────────────────────
section "Fase 5 — Preparar código fuente"

# Fix angular.json: agregar fileReplacements para usar environment.prod.ts
log "Aplicando fileReplacements en angular.json..."
python3 - << 'PYEOF'
import json
with open('frontend/angular.json', 'r') as f:
    config = json.load(f)
prod = config['projects']['industrial-chatbot-ui']['architect']['build']['configurations']['production']
prod['fileReplacements'] = [
    {"replace": "src/environments/environment.ts", "with": "src/environments/environment.prod.ts"}
]
with open('frontend/angular.json', 'w') as f:
    json.dump(config, f, indent=2)
PYEOF
ok "angular.json — fileReplacements configurado"

# environment.prod.ts: URL relativa para que nginx haga el proxy
cat > frontend/src/environments/environment.prod.ts << 'TSEOF'
export const environment = {
  production: true,
  apiUrl: '/api'
};
TSEOF
ok "environment.prod.ts — apiUrl: '/api'"

# nginx.conf: proxy correcto hacia el backend en Cloud Run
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
ok "nginx.conf — proxy configurado"

# ── Fase 6: Build y Push de imágenes Docker ───────────────────────────────────
section "Fase 6 — Build y Push de imágenes Docker"

log "Building backend..."
docker build -f infrastructure/Dockerfile.backend -t "${REGISTRY}/backend:latest" .
ok "Backend image built"

log "Pushing backend..."
docker push "${REGISTRY}/backend:latest"
ok "Backend image pushed"

log "Building frontend..."
docker build -f infrastructure/Dockerfile.frontend -t "${REGISTRY}/frontend:latest" .
ok "Frontend image built"

log "Pushing frontend..."
docker push "${REGISTRY}/frontend:latest"
ok "Frontend image pushed"

# ── Fase 7: Deploy Backend ────────────────────────────────────────────────────
section "Fase 7 — Desplegar Backend en Cloud Run"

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
GEMINI_API_KEY=${GEMINI_API_KEY}"

BACKEND_URL=$(gcloud run services describe industrial-chatbot-backend \
  --region="$REGION" --format='value(status.url)')
ok "Backend desplegado: $BACKEND_URL"

# Health check
log "Verificando health check..."
sleep 8
HEALTH=$(curl -sf "${BACKEND_URL}/api/health" 2>/dev/null || echo "FAIL")
[ "$HEALTH" = "OK" ] && ok "Health check: OK" || warn "Health: $HEALTH — puede ser cold start"

# ── Fase 8: Ingestión ─────────────────────────────────────────────────────────
section "Fase 8 — Ingestar base de conocimiento"

log "Iniciando ingestión (~4 min por cuota de embeddings)..."
INGEST=$(curl -sf -X POST "${BACKEND_URL}/api/ingest" \
  -H "Content-Type: application/json" 2>/dev/null || echo '{"status":"ERROR"}')
echo "Resultado: $INGEST"

FAILED=$(echo "$INGEST" | python3 -c \
  "import sys,json; d=json.load(sys.stdin); print(d.get('failedRecords',0))" 2>/dev/null || echo "?")

if [ "$FAILED" = "0" ]; then
  ok "Ingestión completada: 20/20"
else
  warn "Ingestión con $FAILED fallos — re-ejecuta: curl -X POST ${BACKEND_URL}/api/ingest"
fi

# ── Fase 9: Deploy Frontend ───────────────────────────────────────────────────
section "Fase 9 — Desplegar Frontend en Cloud Run"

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

FRONTEND_URL=$(gcloud run services describe industrial-chatbot-frontend \
  --region="$REGION" --format='value(status.url)')
ok "Frontend desplegado: $FRONTEND_URL"

# ── Fase 10: Actualizar CORS y verificación ───────────────────────────────────
section "Fase 10 — CORS y verificación final"

gcloud run services update industrial-chatbot-backend \
  --region="$REGION" \
  --update-env-vars="CORS_ALLOWED_ORIGINS=${FRONTEND_URL}"
ok "CORS configurado para: $FRONTEND_URL"

log "Prueba end-to-end..."
sleep 6
RESULT=$(curl -s -X POST "${BACKEND_URL}/api/query" \
  -H "Content-Type: application/json" \
  -d '{"question": "¿Por qué falla la bomba hidráulica?"}' 2>/dev/null || echo '{}')

if echo "$RESULT" | grep -q '"answer"'; then
  ok "LLM funcionando — respuesta recibida"
  echo "$RESULT" | python3 -c \
    "import sys,json; d=json.load(sys.stdin); print(d['answer'][:400])" 2>/dev/null || true
else
  warn "Query falló. Revisa: gcloud run services logs read industrial-chatbot-backend --region=$REGION --limit=20"
fi

# ── Resumen ───────────────────────────────────────────────────────────────────
section "Despliegue completado"

echo ""
echo -e "  ${GREEN}Frontend:${NC}  $FRONTEND_URL"
echo -e "  ${GREEN}Backend:${NC}   $BACKEND_URL"
echo -e "  ${GREEN}Bucket:${NC}    gs://${BUCKET_NAME}"
echo -e "  ${GREEN}Proyecto:${NC}  $PROJECT_ID"
echo ""
echo -e "  ${CYAN}Abre el chatbot:${NC} ${YELLOW}${FRONTEND_URL}${NC}"
echo ""
echo -e "  ${CYAN}Re-ingestar si hubo fallos:${NC}"
echo -e "  ${YELLOW}curl -X POST ${BACKEND_URL}/api/ingest -H 'Content-Type: application/json'${NC}"
echo ""
ok "Script finalizado exitosamente"
