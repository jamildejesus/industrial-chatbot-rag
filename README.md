# Chatbot Industrial RAG — POC GCP

Sistema de asistencia técnica industrial basado en **Retrieval-Augmented Generation (RAG)** sobre Google Cloud Platform.

## Arquitectura

```
┌──────────────┐     POST /api/query      ┌──────────────────────────────────────────────┐
│   Angular    │ ─────────────────────────▶│              Spring Boot Backend              │
│  Frontend    │                           │                                              │
│  (Cloud Run) │ ◀─────────────────────── │  ┌─────────────┐  ┌──────────────────────┐  │
└──────────────┘     QueryResponse         │  │ SearchService│  │   GeminiService      │  │
                                           │  │   (cosine)  │  │  (Prompt + Gemini)   │  │
                                           │  └──────┬──────┘  └──────────┬───────────┘  │
                                           │         │                    │              │
                                           └─────────┼────────────────────┼──────────────┘
                                                     │                    │
                              ┌──────────────────────▼────┐  ┌───────────▼──────────────┐
                              │  Firestore                 │  │  Vertex AI               │
                              │  (embeddings + datos)      │  │  text-embedding-004      │
                              └────────────────────────────┘  │  gemini-1.5-flash        │
                                                               └──────────────────────────┘
                                                    ┌──────────────┐
                                                    │  GCS Bucket  │
                                                    │  (Excel)     │
                                                    └──────────────┘
```

## Flujo RAG

1. **Ingestión**: `POST /api/ingest` → Lee Excel de GCS → Genera embeddings → Guarda en Firestore
2. **Consulta**: `POST /api/query` → Genera embedding de pregunta → Similitud coseno vs. Firestore → Top-3 → Prompt → Gemini → Respuesta estructurada

## Stack

| Capa | Tecnología |
|------|-----------|
| Backend | Java 21 + Spring Boot 3.3 |
| Frontend | Angular 18 + Angular Material |
| Embeddings | Vertex AI `text-embedding-004` (768-dim) |
| Generación | Vertex AI `gemini-1.5-flash` |
| Base de datos | Google Cloud Firestore |
| Almacenamiento | Google Cloud Storage |
| Despliegue | Cloud Run + Cloud Build |

## Estructura del Proyecto

```
lauria/
├── backend/                    # Spring Boot application
│   ├── src/main/java/com/lauria/chatbot/
│   │   ├── controller/         # REST endpoints
│   │   ├── service/            # Lógica de negocio (embedding, search, gemini, ingest)
│   │   ├── repository/         # Firestore client
│   │   ├── model/              # KnowledgeEntry, SearchResult
│   │   ├── dto/                # QueryRequest, QueryResponse, IngestResponse
│   │   └── config/             # GCP, VertexAI, CORS, Firestore, Storage
│   └── src/test/               # JUnit 5 + Mockito tests
├── frontend/                   # Angular SPA
│   └── src/app/
│       ├── components/chat/    # Chat UI component
│       ├── services/           # ChatService (HTTP client)
│       └── models/             # TypeScript interfaces
├── scripts/
│   └── generate_excel.py       # Generador de datos industriales (20 registros)
├── infrastructure/
│   ├── Dockerfile.backend      # Multi-stage Java build
│   ├── Dockerfile.frontend     # Multi-stage Node + Nginx
│   ├── docker-compose.yml      # Desarrollo local
│   └── cloudbuild.yaml         # CI/CD pipeline GCP
└── docs/
    └── user-stories.md         # 14 historias de usuario con criterios BDD
```

## Inicio Rápido

### Prerrequisitos

- Java 21 + Maven 3.9+
- Node 20 + npm 10+
- Python 3.11+
- Google Cloud SDK autenticado (`gcloud auth application-default login`)
- Proyecto GCP con APIs habilitadas: Vertex AI, Firestore, Cloud Storage

### 1. Generar datos de prueba

```bash
pip install openpyxl google-cloud-storage
python scripts/generate_excel.py --output industrial_knowledge.xlsx \
    --upload --bucket your-bucket-name
```

### 2. Backend (local)

```bash
cd backend
export GCP_PROJECT_ID=your-project-id
export GCS_BUCKET_NAME=your-bucket-name
mvn spring-boot:run
```

### 3. Frontend (local)

```bash
cd frontend
npm install
npm start
# Acceder a http://localhost:4200
```

### 4. Ingestar datos

```bash
curl -X POST http://localhost:8080/api/ingest
```

### 5. Probar consulta

```bash
curl -X POST http://localhost:8080/api/query \
  -H "Content-Type: application/json" \
  -d '{"question": "¿Por qué falla la bomba hidráulica?"}'
```

## Pruebas

```bash
# Backend
cd backend && mvn test

# Frontend
cd frontend && npm test
```

## Despliegue en Cloud Run

```bash
# Configura el proyecto GCP
gcloud config set project YOUR_PROJECT_ID

# Habilitar APIs necesarias
gcloud services enable run.googleapis.com aiplatform.googleapis.com \
    firestore.googleapis.com storage.googleapis.com cloudbuild.googleapis.com

# Ejecutar pipeline CI/CD
gcloud builds submit --config infrastructure/cloudbuild.yaml \
    --substitutions _GCP_REGION=us-central1,_GCS_BUCKET=your-bucket
```

## Variables de Entorno

| Variable | Default | Descripción |
|----------|---------|-------------|
| `GCP_PROJECT_ID` | — | **Requerido** |
| `GCS_BUCKET_NAME` | — | **Requerido** |
| `GCP_LOCATION` | `us-central1` | Región GCP |
| `EXCEL_FILENAME` | `industrial_knowledge.xlsx` | Nombre del archivo en GCS |
| `FIRESTORE_COLLECTION` | `knowledge_entries` | Colección Firestore |
| `GEMINI_MODEL` | `gemini-1.5-flash` | Modelo de generación |
| `EMBEDDING_MODEL` | `text-embedding-004` | Modelo de embeddings |
| `TOP_K` | `3` | Resultados top-K en búsqueda |

## Estimación de Costos

**Uso moderado (500 consultas/día):** ~$17 USD/mes  
Costo muy por debajo del límite de $100 USD establecido.

## Formato de Respuesta del Chatbot

```markdown
## 1. Problema Identificado
[Descripción del problema]

## 2. Síntomas Relacionados
[Lista de síntomas documentados]

## 3. Causa Raíz
[Causa raíz validada en la base de conocimiento]

## 4. Explicación Técnica
[Relación causa-efecto: síntoma → por qué → causa raíz]

## 5. Contramedida Rápida
[Acción inmediata]

## 6. Solución Definitiva
[Solución permanente]

## 7. Condiciones y Parámetros Relevantes
[Contexto operacional]
```
