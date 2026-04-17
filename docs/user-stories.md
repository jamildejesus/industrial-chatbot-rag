# Historias de Usuario — Chatbot Industrial RAG

**Proyecto:** Sistema de Chatbot Industrial basado en GCP con arquitectura RAG  
**Versión:** 1.0.0  
**Fecha:** 2026-04-16

---

## Tabla de Contenido

1. [Feature: Ingestión de Conocimiento](#feature-ingestión-de-conocimiento)
2. [Feature: Búsqueda Semántica](#feature-búsqueda-semántica)
3. [Feature: Chatbot de Consulta](#feature-chatbot-de-consulta)
4. [Feature: Interfaz Frontend](#feature-interfaz-frontend)
5. [Feature: Seguridad y Operación](#feature-seguridad-y-operación)

---

## Feature: Ingestión de Conocimiento

### US-01 — Carga de Archivo Excel desde Cloud Storage

**Como** administrador del sistema,  
**Quiero** poder subir un archivo Excel con datos industriales a Cloud Storage y disparar el proceso de ingestión,  
**Para** que la base de conocimiento del chatbot sea actualizable sin modificar el código.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Ingestión exitosa | El archivo `industrial_knowledge.xlsx` existe en el bucket GCS configurado | Se llama a `POST /api/ingest` | El sistema retorna `{"status": "SUCCESS", "totalRecords": N, "successfulRecords": N, "failedRecords": 0}` |
| Archivo no encontrado | El bucket existe pero el archivo no está presente | Se llama a `POST /api/ingest` | Se retorna error 500 con mensaje "Archivo no encontrado en GCS" |
| Ingestión parcial | El archivo tiene 20 filas válidas y 2 con datos corruptos | Se llama a `POST /api/ingest` | Status `"PARTIAL"`, `successfulRecords: 20`, `failedRecords: 2` |

**Casos de Prueba:**

- [ ] TC-01-01: Ingestión completa con 20 registros → todos procesados con embedding
- [ ] TC-01-02: Excel con columna Cause vacía → entrada guardada con causa_raiz=""
- [ ] TC-01-03: Bucket incorrecto → excepción manejada, respuesta 500
- [ ] TC-01-04: Re-ingestión sobreescribe colección anterior en Firestore

**Notas Técnicas:**
- El endpoint es idempotente: llama a `deleteAll()` antes de `saveAll()`
- La ingestión genera embeddings con `text-embedding-004` (768 dimensiones)
- Timeout recomendado: 5 minutos para lotes grandes

---

### US-02 — Transformación de Fila Excel a JSON Estructurado

**Como** sistema de ingestión,  
**Quiero** transformar cada fila del Excel a un JSON estructurado con campos normalizados,  
**Para** que la información sea recuperable de forma semántica y estructurada.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Fila completa con 8 síntomas | Una fila con Symptom_1 a Symptom_8 todos con valor | Se parsea la fila | El arreglo `sintomas` contiene los 8 valores |
| Síntomas parciales | Fila con Symptom_1="Ruido", Symptom_2="Vibración", Symptom_3..8 vacíos | Se parsea la fila | `sintomas: ["Ruido", "Vibración"]` (sin vacíos) |
| Fila vacía | Una fila con todas las celdas vacías | Se evalúa la fila | La fila es omitida del resultado |

**Casos de Prueba:**

- [ ] TC-02-01: Síntomas con espacios en blanco son trimmed
- [ ] TC-02-02: Celdas numéricas en columnas de texto son convertidas a string
- [ ] TC-02-03: Primera fila (encabezado) nunca se procesa como dato
- [ ] TC-02-04: Cada entrada generada tiene ID único UUID

**Notas Técnicas:**
- Columnas de índice 0-17 mapeadas a campos del modelo `KnowledgeEntry`
- Síntomas: índices 7-14 (Symptom_1 a Symptom_8)
- Los valores `null` o blank en síntomas son filtrados antes de guardar

---

### US-03 — Generación de Embeddings con Vertex AI

**Como** sistema de procesamiento,  
**Quiero** generar un vector de embedding para cada entrada de la base de conocimiento,  
**Para** poder realizar búsqueda semántica por similitud coseno.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Embedding exitoso | Texto concatenado de problema + síntomas + causa + solución | Se llama a `text-embedding-004` | Retorna lista de 768 doubles |
| Texto muy largo | Texto de 2,000 tokens | Se genera embedding | API acepta texto truncado al límite del modelo |
| Error de API | Vertex AI no disponible | Se intenta generar embedding | Excepción manejada, entrada marcada como fallida en ingestión |

**Casos de Prueba:**

- [ ] TC-03-01: Texto de embedding incluye problema, síntomas, why, causa y solución
- [ ] TC-03-02: Embedding retornado tiene exactamente 768 dimensiones
- [ ] TC-03-03: Embeddings de textos similares tienen similitud coseno > 0.85
- [ ] TC-03-04: Embeddings de textos opuestos tienen similitud coseno < 0.3

**Notas Técnicas:**
- Modelo: `text-embedding-004` vía `PredictionServiceClient`
- Texto para embedding: concatenación de problema + síntomas + why + causa_raiz + contramedida
- El embedding se almacena como `List<Double>` en Firestore

---

## Feature: Búsqueda Semántica

### US-04 — Búsqueda por Similitud Coseno

**Como** sistema de recuperación,  
**Quiero** calcular la similitud coseno entre el embedding de la pregunta y los embeddings de la base de conocimiento,  
**Para** recuperar los K documentos más relevantes.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Búsqueda exitosa | Base con 20 documentos embebidos | Query "falla en bomba hidráulica" | Retorna top-3 documentos ordenados por similitud descendente |
| Sin documentos | Firestore vacío | Se realiza búsqueda | Retorna lista vacía sin error |
| Documentos sin embedding | 5 documentos sin embedding en Firestore | Se realiza búsqueda | Los documentos sin embedding son excluidos |
| Pregunta irrelevante | Query no relacionada con ningún documento | Similitud < 0.5 | Todos los resultados tienen score < 0.5 |

**Casos de Prueba:**

- [ ] TC-04-01: Vectores idénticos → similitud = 1.0
- [ ] TC-04-02: Vectores ortogonales → similitud = 0.0
- [ ] TC-04-03: Vectores opuestos → similitud = -1.0
- [ ] TC-04-04: Vectores de dimensiones distintas → `IllegalArgumentException`
- [ ] TC-04-05: top-K configurable vía variable de entorno `TOP_K`

**Notas Técnicas:**
- Implementación en memoria (sin Matching Engine) para optimizar costos
- Carga completa de Firestore en cada consulta — considerar caché local para escalabilidad
- Similitud mínima para considerar relevante: **0.5** (umbral configurable)

---

### US-05 — Configuración de Parámetros de Búsqueda

**Como** administrador,  
**Quiero** configurar el número de resultados top-K y el umbral mínimo de similitud,  
**Para** ajustar la precisión del sistema según las necesidades operacionales.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| TOP_K=3 (default) | Variable de entorno no configurada | Se realiza búsqueda | Se retornan máximo 3 resultados |
| TOP_K=5 | `VERTEX_AI_TOP_K=5` en entorno | Se realiza búsqueda | Se retornan máximo 5 resultados |
| Umbral no alcanzado | Todos los docs tienen similitud < 0.5 | Se llama a Gemini | Gemini recibe mensaje de "no encontrado" |

**Notas Técnicas:**
- Configurado en `application.yml` bajo `vertex-ai.top-k`
- Umbral de similitud hardcoded en `GeminiService.generateAnswer()` (0.5)

---

## Feature: Chatbot de Consulta

### US-06 — Endpoint de Consulta RAG

**Como** técnico industrial,  
**Quiero** enviar una descripción de problema al endpoint `/api/query`,  
**Para** recibir una respuesta estructurada basada en la base de conocimiento.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Consulta con resultado | Base de conocimiento con datos y pregunta relevante | `POST /api/query {"question": "..."}` | Respuesta 200 con `answer`, `sources`, `found: true` |
| Sin coincidencia | Pregunta totalmente irrelevante (similitud < 0.5) | `POST /api/query` | `found: false`, `answer` contiene "No hay solución registrada" |
| Pregunta vacía | `{"question": ""}` | `POST /api/query` | Respuesta 400 Bad Request con mensaje de validación |
| Pregunta muy corta | `{"question": "abc"}` | `POST /api/query` | Respuesta 400 Bad Request |
| Pregunta muy larga | question > 1000 caracteres | `POST /api/query` | Respuesta 400 Bad Request |

**Casos de Prueba:**

- [ ] TC-06-01: Respuesta incluye `timestamp` en formato ISO 8601
- [ ] TC-06-02: `sources` lista los problemas recuperados con su score
- [ ] TC-06-03: Logs registran: pregunta + documentos recuperados + longitud de respuesta
- [ ] TC-06-04: El campo `answer` nunca es null (puede ser mensaje de no encontrado)

**Notas Técnicas:**
- Validación con Jakarta Bean Validation: `@NotBlank`, `@Size(min=5, max=1000)`
- El endpoint es síncrono; timeout de cliente recomendado: 60 segundos

---

### US-07 — Generación de Respuesta con Gemini (Prompt Engineering)

**Como** sistema de generación,  
**Quiero** construir un prompt estructurado con el contexto recuperado y enviarlo a Gemini,  
**Para** obtener una respuesta técnica en formato estándar de 7 secciones.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Respuesta estructurada | 3 documentos relevantes recuperados | Se invoca Gemini | Respuesta contiene las 7 secciones numeradas |
| Respaldo a datos | Pregunta sobre temperatura de motor | Se invoca Gemini | Respuesta contiene SOLO datos del contexto recuperado, NO datos inventados |
| Sin contexto | Lista vacía de resultados | Se invoca Gemini | Retorna mensaje estándar sin llamar a Gemini |
| Score bajo | Mejor resultado con similitud 0.3 | Se invoca `generateAnswer()` | Retorna mensaje de no encontrado sin llamar a Gemini |

**Formato de respuesta obligatorio:**
```
## 1. Problema Identificado
## 2. Síntomas Relacionados
## 3. Causa Raíz
## 4. Explicación Técnica
## 5. Contramedida Rápida
## 6. Solución Definitiva
## 7. Condiciones y Parámetros Relevantes
```

**Casos de Prueba:**

- [ ] TC-07-01: Prompt incluye instrucción "No inventes datos"
- [ ] TC-07-02: Temperatura de Gemini configurada en 0.1 (respuestas deterministas)
- [ ] TC-07-03: `maxOutputTokens` configurable (default: 2048)
- [ ] TC-07-04: Formato Markdown en la respuesta de Gemini

**Notas Técnicas:**
- Modelo: `gemini-1.5-flash` (optimizado por costo)
- `temperature: 0.1` para minimizar alucinaciones
- Contexto incluye similitud de cada documento recuperado

---

## Feature: Interfaz Frontend

### US-08 — Interfaz de Chat Industrial

**Como** técnico industrial,  
**Quiero** interactuar con el chatbot a través de una interfaz tipo chat en el navegador,  
**Para** consultar soluciones de manera intuitiva sin conocimientos técnicos de API.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Envío de mensaje | Usuario escribe pregunta y presiona Enter | Se envía el mensaje | Mensaje aparece en burbuja azul a la derecha |
| Respuesta del asistente | Backend retorna respuesta | Respuesta llega al frontend | Aparece burbuja blanca con formato Markdown renderizado |
| Indicador de carga | Usuario envía pregunta | Antes de recibir respuesta | Se muestra spinner con texto "Analizando base de conocimiento..." |
| Estado de error | Backend retorna error 500 | Se recibe el error | Aparece burbuja roja con mensaje amigable |
| Fuentes recuperadas | Respuesta incluye `sources` | Se renderiza la respuesta | Panel expandible muestra documentos fuente con porcentaje de similitud |

**Casos de Prueba:**

- [ ] TC-08-01: Enter envía mensaje; Shift+Enter agrega nueva línea
- [ ] TC-08-02: Botón de envío deshabilitado durante carga
- [ ] TC-08-03: Input vaciado después de enviar
- [ ] TC-08-04: Scroll automático al último mensaje
- [ ] TC-08-05: Botón "Limpiar conversación" reinicia a mensaje de bienvenida
- [ ] TC-08-06: Ejemplos de consultas clickeables rellenan el input

**Notas Técnicas:**
- Framework: Angular 18 Standalone Components
- UI: Angular Material 18 con tema azul industrial
- Renderizado de Markdown: implementado con `innerHTML` + formato manual

---

### US-09 — Ejemplos de Consultas Predefinidas

**Como** técnico nuevo en el sistema,  
**Quiero** ver ejemplos de consultas al iniciar la conversación,  
**Para** entender cómo formular preguntas al chatbot.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Vista inicial | Chatbot sin mensajes del usuario | Se carga la app | Se muestran 4 botones de ejemplo |
| Clic en ejemplo | Usuario hace clic en un ejemplo | Se hace clic | El texto del ejemplo llena el input sin enviarse |
| Ocultar ejemplos | Usuario envía primer mensaje | Se envía mensaje | Los ejemplos desaparecen del área |

**Notas Técnicas:**
- Condición de visibilidad: `messages.length <= 1` (solo mensaje de bienvenida)
- Los ejemplos son `@Input()` hardcoded en el componente

---

### US-10 — Manejo de Errores de Conexión en Frontend

**Como** técnico operando el sistema,  
**Quiero** recibir mensajes de error comprensibles cuando el servidor no está disponible,  
**Para** saber qué acción tomar sin necesitar conocimientos técnicos.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Error 400 | Backend valida pregunta inválida | Se recibe 400 | "La pregunta ingresada no es válida" |
| Error 500 | Error interno del servidor | Se recibe 500 | "Error interno del servidor. Intente nuevamente." |
| Sin conexión | Backend no disponible | Status 0 | "No se puede conectar con el servidor. Verifique la conexión." |
| Timeout | Respuesta tarda >60 segundos | Timeout del HttpClient | Mensaje de error con opción de reintentar |

**Notas Técnicas:**
- Errores manejados en `ChatService.handleError()`
- Timeout de 60 segundos configurado con operador `timeout()` de RxJS

---

## Feature: Seguridad y Operación

### US-11 — Autenticación con Service Account en GCP

**Como** equipo de operaciones,  
**Quiero** que el backend use una Service Account de GCP con permisos mínimos necesarios,  
**Para** cumplir con el principio de menor privilegio.

**Criterios de Aceptación:**

| Escenario | Given | When | Then |
|-----------|-------|------|------|
| Cloud Run con SA | Service Account asignada al servicio Cloud Run | El backend inicia | Las credenciales se cargan automáticamente sin variables de entorno explícitas |
| Permisos insuficientes | SA sin permiso `storage.objects.get` | Se intenta ingestión | Error de autorización claro en logs |

**Roles mínimos requeridos para la Service Account:**

| Rol IAM | Justificación |
|---------|---------------|
| `roles/storage.objectViewer` | Leer Excel de GCS |
| `roles/datastore.user` | Leer/escribir Firestore |
| `roles/aiplatform.user` | Llamar a Vertex AI Embeddings y Gemini |

**Notas Técnicas:**
- En Cloud Run: usar SA adjunta al servicio (Application Default Credentials)
- En desarrollo local: usar `GOOGLE_APPLICATION_CREDENTIALS` con archivo JSON

---

### US-12 — Configuración por Variables de Entorno

**Como** equipo DevOps,  
**Quiero** que todos los parámetros de configuración sean configurables por variables de entorno,  
**Para** desplegar el sistema en diferentes entornos (dev, staging, prod) sin modificar código.

**Criterios de Aceptación:**

| Variable | Valor Default | Requerida |
|----------|---------------|-----------|
| `GCP_PROJECT_ID` | `your-gcp-project-id` | Sí |
| `GCP_LOCATION` | `us-central1` | No |
| `GCS_BUCKET_NAME` | `industrial-knowledge-bucket` | Sí |
| `EXCEL_FILENAME` | `industrial_knowledge.xlsx` | No |
| `FIRESTORE_COLLECTION` | `knowledge_entries` | No |
| `GEMINI_MODEL` | `gemini-1.5-flash` | No |
| `EMBEDDING_MODEL` | `text-embedding-004` | No |
| `TOP_K` | `3` | No |

**Casos de Prueba:**

- [ ] TC-12-01: App arranca con solo `GCP_PROJECT_ID` y `GCS_BUCKET_NAME` definidas
- [ ] TC-12-02: Cambiar `GEMINI_MODEL` a `gemini-1.5-pro` sin recompilar

**Notas Técnicas:**
- Configuración externalizada en `application.yml` con prefix `gcp` y `vertex-ai`
- Usando `@ConfigurationProperties` con clases `GcpProperties` y `VertexAIProperties`

---

### US-13 — Observabilidad y Trazabilidad

**Como** equipo de soporte técnico,  
**Quiero** que el sistema registre en logs la pregunta, los documentos recuperados y la respuesta generada,  
**Para** poder auditar el comportamiento del sistema y diagnosticar problemas.

**Criterios de Aceptación:**

| Evento | Nivel de Log | Contenido |
|--------|-------------|-----------|
| Pregunta recibida | INFO | Texto completo de la pregunta |
| Documentos recuperados | DEBUG | Problema + score de similitud para cada resultado |
| Respuesta generada | INFO | Longitud de respuesta en caracteres |
| Error de embedding | ERROR | Stack trace + texto que falló (truncado) |
| Ingestión completada | INFO | Total, exitosos y fallidos |

**Notas Técnicas:**
- Logger: SLF4J con Logback (incluido en Spring Boot)
- En Cloud Run: logs se envían automáticamente a Cloud Logging
- Nivel configurable: `logging.level.com.lauria.chatbot=DEBUG`

---

### US-14 — Optimización de Costos GCP

**Como** responsable financiero del proyecto,  
**Quiero** que el sistema opere con un costo mensual menor a $100 USD,  
**Para** que el POC sea viable económicamente.

**Estimación de Costos Mensuales (uso moderado: 500 consultas/día):**

| Servicio | Uso | Costo estimado |
|---------|-----|---------------|
| Vertex AI Embeddings (`text-embedding-004`) | 500 req/día × 30 días | ~$0.30/mes |
| Vertex AI Gemini 1.5 Flash | 500 req/día × 2K tokens promedio | ~$9/mes |
| Cloud Run (backend) | 500 req/día, 1 CPU, 1GB | ~$5/mes |
| Cloud Run (frontend) | 500 req/día, 0.25 CPU | ~$2/mes |
| Cloud Firestore | 20 docs, 1K reads/día | ~$0.50/mes |
| Cloud Storage | 1 archivo Excel ~100KB | ~$0.01/mes |
| **Total estimado** | | **~$17/mes** |

**Decisiones de diseño para optimizar costos:**
- `gemini-1.5-flash` (más económico que Pro o Ultra)
- Sin Matching Engine (implementación in-memory de similitud coseno)
- `min-instances=0` en Cloud Run (escala a cero cuando no hay tráfico)
- Similitud calculada en Java sin servicios adicionales

---

*Documento generado para el POC de Chatbot Industrial RAG — Versión 1.0.0*
