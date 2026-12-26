# Intelligent Backend Assistant

A Spring Boot and Spring AI backend that answers questions from your own documents, with source references, and can call controlled Java tools.

## Features

- Document ingestion, semantic search and RAG chat over PostgreSQL with `pgvector`.
- Two read-only tools the model can call: order status and shipping cost.
- Ollama by default, with Anthropic as an optional chat provider.

The language model interprets requests and produces responses. The application remains responsible for business rules, data access, validation and tool execution.

## Architecture

```text
Client
  |
  v
REST API / Controller
  |
  v
ChatService / AI Orchestrator
  |
  +--> ChatClient ------------------> LLM provider
  |
  +--> RAG service -----------------> Embeddings + pgvector
  |
  +--> Java tools ------------------> Order lookup and shipping rules
```

The language model is responsible for interpreting requests and producing responses. The application remains responsible for business rules, authorization, data access, validation, and tool execution.

## Current Status

Implemented and tested:

- Spring Boot application with a Spring AI `ChatClient` and a basic chat endpoint (`POST /api/chat`).
- **Document ingestion** (`POST /api/v1/documents`): validation, token-based chunking, embeddings, storage in pgvector with source metadata. Re-ingesting the same `externalId` replaces the previous chunks in one transaction, so a failed re-ingestion leaves the old version intact.
- **Semantic search** (`GET /api/v1/documents/search`): `topK` bounded to 1..20 (enforced in the service), configurable similarity threshold.
- **RAG chat** (`POST /api/v1/chat`): retrieves relevant chunks, builds a prompt that treats them as untrusted data, and returns the answer with source references. With no relevant context it tells the model so and returns no sources.
- Consistent `ProblemDetail` errors: 400 for invalid input, 503 for database or model-service outages, 500 for unexpected failures, with no internal details in the body.
- **Tool calling** in RAG chat: `getOrderStatus` (sample orders `ORD-1001` to `ORD-1003`) and `calculateShippingCost` (`DOMESTIC` or `INTERNATIONAL`).
- 67 automated tests, including Testcontainers integration tests against a real pgvector database.

Not implemented yet: MCP integration, Ollama and database timeouts, structured logging beyond the basics.

Not verified in this repository's test run: the real Ollama models (`llama3.2`, `nomic-embed-text`). Tests use a deterministic embedding stub and a scripted chat model. The default similarity threshold (`0.5`) should be tuned against real embeddings.

## Technology Stack

- Java 21
- Spring Boot 4
- Spring AI 2
- Maven
- PostgreSQL
- `pgvector`
- Testcontainers
- Docker Compose

## Running PostgreSQL

Start the local PostgreSQL and pgvector database:

```bash
docker compose up -d
```

The default database configuration is:

```text
Database: assistant
Username: assistant (local development default)
Password: assistant (local development default)
Host: localhost
Port: 5432
```

## Configuration

Install Ollama and pull the configured chat and embedding models before starting the application. The default embedding model is `nomic-embed-text` and produces 768-dimensional vectors; if you change the embedding model, set `EMBEDDING_DIMENSIONS` to match it. A model change and dimension change must be treated as one change: existing pgvector data must be re-embedded and the vector-store schema must be recreated or migrated before writes resume.

PowerShell:

```powershell
ollama pull llama3.2
ollama pull nomic-embed-text
```

The application configuration can be found in:

```text
src/main/resources/application.yml
```

Database and model settings can be overridden with environment variables such as:

- `OLLAMA_BASE_URL`
- `OLLAMA_CHAT_MODEL`
- `OLLAMA_EMBEDDING_MODEL`
- `DB_URL`
- `DB_USERNAME`
- `DB_PASSWORD`
- `EMBEDDING_DIMENSIONS`

The database defaults above are for local Docker Compose development only. Non-development deployments must provide database credentials through a secret mechanism and must not expose the database with these defaults. The default Ollama URL is local cleartext HTTP; remote deployments should use a network-controlled, authenticated TLS endpoint and restrict `OLLAMA_BASE_URL` to an approved service. For reproducible deployments, pin chat and embedding model versions according to the approved model provenance policy rather than relying on floating model names.

## Chat provider

Ollama is the default. To use the Anthropic API (billed per token), set your own key and switch the provider. Embeddings stay on Ollama, so no re-ingestion is needed.

```powershell
$env:CHAT_PROVIDER = "anthropic"
$env:ANTHROPIC_API_KEY = "<your key>"
```

`ANTHROPIC_CHAT_MODEL` and `ANTHROPIC_MAX_TOKENS` are optional. With this provider the question and the retrieved document text are sent to Anthropic.

Each model call logs the model, input and output tokens, latency and estimated cost. Prices are configured under `assistant.llm.pricing`.

## Build

From the project root:

```bash
mvn clean install
```

For Testcontainers integration tests, Docker must be running. The build needs JDK 21 (set `JAVA_HOME` accordingly).

## API usage

Start the database and the application (Ollama running with both models pulled):

```bash
docker compose up -d
mvn spring-boot:run
```

Ingest (or replace) a document:

```bash
curl -X POST http://localhost:8080/api/v1/documents \
  -H "Content-Type: application/json" \
  -d '{"externalId":"policy-001","title":"Refund Policy","content":"Customers can request a refund within 30 days of purchase."}'
# {"externalId":"policy-001","chunks":1}
```

Search:

```bash
curl "http://localhost:8080/api/v1/documents/search?query=refund&topK=5"
```

Ask a question (answer plus sources):

```bash
curl -X POST http://localhost:8080/api/v1/chat \
  -H "Content-Type: application/json" \
  -d '{"message":"What is the refund period?"}'
# {"answer":"...","sources":[{"externalId":"policy-001","title":"Refund Policy"}]}
```

RAG settings (`assistant.rag.*`) can be overridden with `RAG_CHUNK_SIZE_TOKENS`, `RAG_SIMILARITY_THRESHOLD`, `RAG_DEFAULT_TOP_K` and `RAG_MAX_TOP_K`.

## Testing

```bash
mvn test
```

- Unit tests cover chunking, ingestion, search bounds, RAG prompt construction (context reaches the model, no-context behaviour, untrusted text cannot close the context block) and error mapping.
- `RagPipelineIntegrationTest` uses a pgvector Testcontainer (Docker required; skipped with a visible reason when Docker is absent). It covers ingestion, search, source metadata, replacement on re-ingestion and rollback when embedding fails.

## Design notes and tradeoffs

- **Atomic replacement:** old chunks are deleted and new ones inserted inside one `@Transactional` method. Embeddings are computed during the insert, so an embedding failure rolls the deletion back. Tradeoff: the transaction stays open during the embedding calls.
- **Explicit retrieval instead of an advisor:** keeps source mapping and the no-context behaviour under application control.
- **Prompt safety:** retrieved text is delimited, labelled as untrusted, and `<` is escaped so a document cannot close the context block. This reduces but does not eliminate prompt-injection risk.
- **Sources** list the retrieved chunks above the threshold, not necessarily what the model used.
- `POST /api/chat` is kept unchanged for compatibility.

## Guiding Principles

- Keep model behavior separate from business logic.
- Never trust model-generated arguments without validation.
- Keep tools narrow, explicit, and authorized.
- Prefer grounded answers over confident guesses.
- Test retrieval quality and tool behavior, not only Java compilation.
- Treat prompts, model configuration, and evaluation data as versioned application assets.
