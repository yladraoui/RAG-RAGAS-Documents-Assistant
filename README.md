# AI-Powered Document Assistant

An academic demonstration project showing semantic document retrieval and contextual information extraction using Retrieval-Augmented Generation (RAG). Built as a JavaFX desktop application combining fast OpenAI-compatible cloud LLM inference (Groq) with local in-process ONNX embeddings.

## Project Description

The AI-Powered Document Assistant imports PDF and Word (.docx) documents, processes them into semantic chunks, and enables users to ask questions about the document content using RAG across one or many documents. It also supports structured information extraction from the document into typed Java DTOs / JSON.

- **Multi-document support** — Import one or many PDF and/or DOCX files at once; each document is indexed independently and can be listed, selected, or deleted.
- **Chat & Structured Extraction:** Spring AI OpenAI-compatible starter (`spring-ai-starter-model-openai`) configured for Groq (`llama-3.3-70b-versatile`).
- **Local Embeddings & Vector Store:** Spring AI Transformers (`spring-ai-starter-model-transformers`) running the `all-MiniLM-L6-v2` ONNX model in-process inside the JVM (384 dimensions) paired with Spring AI's `SimpleVectorStore` — no external embedding server or vector database required.
- **Source citations** — Every RAG answer includes programmatic source references (document name, page number, passage) built from chunk metadata; the LLM never invents page numbers or document names.

## Main Features

1. **Document Import (PDF & DOCX)** — Extract text from PDF documents page by page using Apache PDFBox and from .docx files using Apache POI, preserving reading order (paragraphs and tables in document order). Automatic chunking (configurable size/overlap) preserves page references where available. Multi-select file chooser accepts `.pdf` and `.docx`; each file is validated and imported independently (one bad file doesn't block the others).

2. **File Validation & Error Handling** — Checks extension AND content type (magic bytes). Configurable max file size (default 10 MB) and max files per upload (default 5). Typed exceptions with user-facing messages: `UnsupportedFileTypeException` (415), `FileTooLargeException` (413), `EmptyDocumentException` (422), `CorruptedFileException` (400).

3. **Document Management (T9)** — List all imported documents, select which documents a question applies to (default: all), per-document checkboxes with Select All/None, and per-document Delete (removes from document store, vector index, and UI).

4. **RAG Question Answering** — Ask natural-language questions about the imported document(s). Retrieves the top-3 most relevant chunks via semantic similarity search (`all-MiniLM-L6-v2` + `SimpleVectorStore`) constrained by a character budget (default 4000 chars) so prompts stay within Groq context limits. Generates a grounded answer using `llama-3.3-70b-versatile`, with programmatic citations referencing the source document and page numbers. Groq 429 (rate limit) errors are retried with exponential backoff.

5. **Structured Information Extraction** — Extract information in four categories:
   - Key concepts and definitions
   - Technologies and tools mentioned
   - Important dates
   - Main conclusions

   Results are returned as structured JSON with page references where available.

6. **Desktop Interface** — Single-window JavaFX application with three tabbed sections (Document, RAG Chat, Extraction), CSS styling, and background task execution for responsive UI during AI operations.

## Architecture

The application runs as a single JVM process with no embedded web server:

```
+-------------------------------------------------------------------+
|                        JavaFX Desktop UI                          |
|  [Document] [RAG Chat] [Extraction]  (tabbed interface)           |
+-------------------------------------------------------------------+
|  DocumentIngestionService  DocumentService   RagService           |
|  (PDFBox + POI loaders)    (CRUD + chunks)   (Retriever + LLM)    |
|  ExtractionService                                       ChatService |
+-------------------------------------------------------------------+
|  SemanticSearchService                                            |
|  (Spring AI SimpleVectorStore + Cosine Similarity)                |
+-------------------------------------------------------------------+
|  Spring AI: ChatClient (OpenAI/Groq) + TransformersEmbeddingModel |
+-------------------------------------------------------------------+
|  Groq Cloud API (https://api.groq.com/openai)                     |
|  Chat: llama-3.3-70b-versatile                                    |
|  Local In-Process ONNX: all-MiniLM-L6-v2 (384 dimensions)         |
+-------------------------------------------------------------------+
```

**Key design decisions:**
- **Spring Boot without web server** — `spring.main.web-application-type=none`, no `spring-boot-starter-web`
- **JavaFX + Spring in one JVM** — JavaFX `Application` bootstraps a Spring `AnnotationConfigApplicationContext` in `init()`, UI owns the FX thread, AI calls run on background threads
- **In-memory `SimpleVectorStore`** — Uses Spring AI's `SimpleVectorStore` with local ONNX embeddings (no Docker, no external database)
- **In-process embeddings** — `TransformersEmbeddingModel` (`all-MiniLM-L6-v2`, 384 dimensions) runs inside the JVM with no external embedding service
- **Document loader abstraction** — `DocumentLoader` interface + `DocumentLoaderRegistry` (Open/Closed); `PdfDocumentLoader` (PDFBox) and `DocxLoader` (Apache POI) registered as Spring beans
- **Programmatic citations** — Page numbers and document references come from chunk metadata, never invented by the LLM
- **Dependency inversion** — Business code depends on interfaces (`DocumentLoader`, `Retriever`, `Chunker`, `DocumentRepository`, `ChunkRepository`)

## Technologies

| Component | Version | Purpose |
|-----------|---------|---------|
| Java | 21 | Runtime language |
| Maven | 3.9.x | Build & dependency management |
| Spring Boot | 3.4.5 | Application context (no web server) |
| Spring AI | 1.0.0 | ChatClient, OpenAI-compatible Groq client, Transformers ONNX, SimpleVectorStore |
| JavaFX | 21 | Desktop UI |
| Apache PDFBox | 3.0.3 | PDF text extraction |
| Apache POI | 5.2.5 | Word (.docx) text extraction |
| Jackson | via Spring Boot | JSON parsing for extraction |
| JUnit 5 | 5.11.3 | Testing |

## Prerequisites

- **Java 21** JDK (e.g., `jdk-21.0.8`)
- **Maven** 3.9+
- **Groq API Key** (free tier available at https://console.groq.com)

### Hardware

The application runs comfortably on modest hardware (8 GB RAM or less) since LLM inference is offloaded to Groq and `all-MiniLM-L6-v2` ONNX embeddings are lightweight in-process.

## Limits

| Setting | Default | Configurable via |
|---------|---------|------------------|
| Max file size | 10 MB | `document.max-file-size` (application.properties) |
| Max files per upload | 5 | `document.max-files` |
| Allowed types | `.pdf`, `.docx` | `document.allowed-types` |
| RAG top-K chunks | 3 | `RagService.TOP_K` |
| Max context chars | 4000 | `RagService.MAX_CONTEXT_CHARS` |
| Groq 429 max retries | 3 | `ChatService.MAX_RETRIES` |

## Groq API Key Setup

1. Create an API key at [Groq Console](https://console.groq.com/keys).
2. Set the `GROQ_API_KEY` environment variable before running tests or launching the application:

**PowerShell (Windows):**
```powershell
$env:GROQ_API_KEY="gsk_your_actual_groq_api_key"
```

**Command Prompt (Windows):**
```cmd
set GROQ_API_KEY=gsk_your_actual_groq_api_key
```

**Bash (Linux/macOS):**
```bash
export GROQ_API_KEY="gsk_your_actual_groq_api_key"
```

> **Note:** On the very first run, Spring AI Transformers downloads and caches the `all-MiniLM-L6-v2` ONNX model and tokenizer into your system temp directory (`spring-ai-onnx-model`). Subsequent runs load directly from the local cache.

## Maven Setup

```powershell
# Verify Java 21 is used
$env:JAVA_HOME="C:\Program Files\Java\jdk-21.0.8_windows-x64_bin\jdk-21.0.8"

# Set your Groq API key
$env:GROQ_API_KEY="gsk_your_actual_groq_api_key"

# Compile
mvn clean compile

# Run tests (tests calling Groq LLM require GROQ_API_KEY to be set)
mvn test

# Package
mvn package

# Run the application
mvn exec:java
```

The `pom.xml` uses the Spring AI BOM (`1.0.0`) for dependency management and Spring Boot `3.4.5` for the application context.

## How to Run the Application

```powershell
# Set Java 21 as the active JDK
$env:JAVA_HOME="C:\Program Files\Java\jdk-21.0.8_windows-x64_bin\jdk-21.0.8"

# Set your Groq API key
$env:GROQ_API_KEY="gsk_your_actual_groq_api_key"

# Compile and run
mvn clean compile
mvn exec:java
```

**Using the application:**

1. **Document tab** — Click "Import Document(s)" to select one or more PDF / .docx files (multi-select supported). Each file is validated, imported, and indexed independently; results are reported per file. The imported documents panel lists all documents with per-document checkboxes, Select All/None, and Delete.

2. **RAG Chat tab** — Type a question about the imported document(s) and click "Send". The answer appears with source citations showing the document name and page number for each referenced passage. Use the document list to scope questions to specific documents.

3. **Extraction tab** — Select an extraction category (Key Concepts, Technologies, Important Dates, Main Conclusions) and click "Extract". Structured results appear with optional JSON view.

## Example Questions

After importing a document, try questions like:

- "What is the main topic of this document?"
- "When was the company founded?"
- "What technologies are mentioned?"
- "What are the key conclusions?"
- "Who is responsible for employee onboarding?"

## RAG Pipeline Explanation

The RAG pipeline works as follows:

1. **Document ingestion** — PDF/DOCX text is extracted (page by page for PDF; paragraphs and tables in order for DOCX). Text is divided into overlapping chunks (~1000 characters, ~150 character overlap). Each chunk carries metadata: source filename, page number (when known), chunk index, and document id.
2. **Indexing** — Each chunk is converted to a Spring AI `Document` with its metadata. The local `TransformersEmbeddingModel` (`all-MiniLM-L6-v2` ONNX) generates a 384-dimensional vector for each chunk. Documents and vectors are stored in Spring AI's `SimpleVectorStore`, accumulated across documents.
3. **Query** — The user's question is embedded using the same local `TransformersEmbeddingModel`.
4. **Retrieval** — Cosine similarity search in `SimpleVectorStore` finds the top-3 most relevant chunks, constrained by a character budget (default 4000 chars). Optionally scoped to selected document ids.
5. **Context construction** — Retrieved chunks are assembled into a context block with source attributions (document name, page number).
6. **Generation** — A system prompt instructs `llama-3.3-70b-versatile` to answer only from the supplied context, avoid inventing facts, and state when information is insufficient. Groq 429 errors are retried with exponential backoff.
7. **Citations** — Source references are generated programmatically from chunk metadata — the LLM never invents page numbers or document names.
8. **Response** — The answer is returned with a list of source references (document, page, passage).

## Known Limitations

- **Multi-document but in-memory** — Multiple documents supported, but all data is in-memory; lost when the application closes.
- **No OCR** — Scanned/image-only PDFs cannot be processed; only text-based PDFs are supported.
- **DOCX page count** — DOCX has no fixed page model; reports `pageCount=null` with a single pseudo-page chunk reference.
- **Embedding dimension fixed at 384** — Matches `all-MiniLM-L6-v2` ONNX default configuration.
- **No persistent storage** — Vector store is in-memory; data is lost when the application closes.
- **No user accounts or authentication** — Single-user desktop application by design.
- **Chunking is character-based** — Chunks may split mid-sentence.

## Test Coverage

Unit and integration tests cover:

- `AiIntegrationTest` — Spring AI bean wiring (`TransformersEmbeddingModel`, `SimpleVectorStore`, `ChatService`), 384-dim ONNX vectors, and Groq chat completion (when `GROQ_API_KEY` is set)
- `DocumentIngestionServiceTest` — Document import (PDF + DOCX), chunking, page references, error handling
- `DocumentServiceTest` — Document CRUD over `InMemoryDocumentRepository`, chunk store/remove
- `DocumentValidatorTest` — File type validation (extension + magic bytes), size limits, emptiness, too many files
- `DocxLoaderTest` — DOCX loading (paragraphs + tables), registry routing, unsupported/missing file handling
- `MultiFileUploadTest` — Mixed valid/invalid uploads, one-bad-file-doesn't-block-others, per-file error codes
- `SemanticSearchServiceIntegrationTest` — Semantic retrieval with `SimpleVectorStore`, scores, metadata, and 384-dim embeddings
- `SemanticSearchServiceDemoTest` — Multi-document semantic search demo
- `RagServiceIntegrationTest` — Grounded QA with citations, empty-question validation, and insufficient-info handling (live LLM assertions when `GROQ_API_KEY` is set)
- `RagServiceTest` — Sources (filename/page/chunk/passage), multiple sources, empty results fallback, empty question rejection, missing API key, empty-model fallback, markdown stripping, context metadata
- `RagServiceDocumentSelectionTest` — Scoped retrieval by document ids, select all, immutable copy, no selection, empty selection
- `DefaultRetrieverTest` — Character budget, first-chunk-always-included, empty results, top-K limit, empty/null query, invalid parameters, multi-chunk budget, metadata preservation, document filtering
- `ChatServiceTest` — Groq 429 retry with backoff, throw after max retries, no retry on non-429, first-attempt success, 429 detection

Tests calling Groq LLM (`*IntegrationTest` classes) are gated behind `GROQ_API_KEY` and skipped when not set.

## REST API (T12 — RAGAS evaluation)

A standalone Spring Boot web application (`org.mql.documentassistant.web.RestApiApplication`)
exposes a REST API over the existing business services. It is intended for use by
the T12 RAGAS evaluation script and does not affect the desktop app (`DocumentAssistantApp`
runs with `WebApplicationType.NONE`).

### Start the REST API

```powershell
# Set Java 21 and Groq API key
$env:JAVA_HOME="C:\Program Files\Java\jdk-21.0.8_windows-x64_bin\jdk-21.0.8"
$env:GROQ_API_KEY="gsk_your_actual_groq_api_key"

# Run the REST API (embeds Tomcat on port 8080)
mvn exec:java -DmainClass=org.mql.documentassistant.web.RestApiApplication
```

### Endpoints

**`POST /api/documents/import`** (multipart/form-data)
- Form field: `files` (one or more `.pdf` / `.docx`)
- Response: per-file results with `status`, `documentId`, `pageCount`, `chunkCount`, `error`.

**`POST /api/rag/question`** (application/json)
- Body: `{ "question": "...", "documentIds": ["uuid1", "uuid2"] }` (documentIds optional)
- Response: `RagResponse` with `answer`, `sources`, `context`, `contexts`.

### Example (PowerShell)

```powershell
$files = @{ files = (Get-Item "paper.pdf").OpenRead() }
Invoke-RestMethod -Uri "http://localhost:8080/api/documents/import" -Method Post -Form $files

$body = @{ question = "What is RAG?" } | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/api/rag/question" -Method Post -ContentType "application/json" -Body $body
```

## RAGAS Evaluation (T12)

The `/evaluation` directory contains a standalone Python script that evaluates the RAG
pipeline using the [RAGAS](https://github.com/explodinggradients/ragas) library. It calls
only the REST API (no Java code changes required).

### Run the evaluation

```powershell
# 1. Install evaluation dependencies (separate virtualenv recommended)
pip install -r evaluation/requirements-eval.txt

# 2. Set Groq API key (used as the judge LLM)
$env:GROQ_API_KEY="gsk_your_actual_groq_api_key"

# 3. Start the REST API (in a separate terminal)
mvn exec:java -DmainClass=org.mql.documentassistant.web.RestApiApplication

# 4. Run the evaluation (all 15 questions)
python evaluation/evaluate.py

# 5. Run a subset of questions
python evaluation/evaluate.py --limit 5

# 6. Point at a different API base URL
python evaluation/evaluate.py --base-url http://localhost:9090
```

Results are saved to `evaluation/results/report.json` and a summary table is printed to
stdout. Metrics computed: faithfulness, answer_relevancy, context_precision, context_recall.

## Roadmap

See `AGENTS.md` for the full task roadmap and progress checklist.
