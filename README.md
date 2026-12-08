# AI-Powered Document Assistant

An academic demonstration project showing semantic document retrieval and contextual information extraction using Retrieval-Augmented Generation (RAG). Built as a JavaFX desktop application combining fast OpenAI-compatible cloud LLM inference (Groq) with local in-process ONNX embeddings.

## Project Description

The AI-Powered Document Assistant imports PDF documents, processes them into semantic chunks, and enables users to ask questions about the document content using RAG. It also supports structured information extraction from the document into typed Java DTOs / JSON.

- **Chat & Structured Extraction:** Spring AI OpenAI-compatible starter (`spring-ai-starter-model-openai`) configured for Groq (`llama-3.3-70b-versatile`).
- **Local Embeddings & Vector Store:** Spring AI Transformers (`spring-ai-starter-model-transformers`) running the `all-MiniLM-L6-v2` ONNX model in-process inside the JVM (384 dimensions) paired with Spring AI's `SimpleVectorStore` — no external embedding server or vector database required.

## Main Features

1. **PDF Import & Processing** — Extract text from PDF documents page by page using Apache PDFBox, with automatic chunking (configurable size/overlap) that preserves page references.

2. **RAG Question Answering** — Ask natural-language questions about the imported document. The system retrieves the top-3 most relevant chunks via semantic similarity search (`all-MiniLM-L6-v2` + `SimpleVectorStore`) and generates a grounded answer using `llama-3.3-70b-versatile`, with programmatic citations referencing the source document and page numbers.

3. **Structured Information Extraction** — Extract information in four categories:
   - Key concepts and definitions
   - Technologies and tools mentioned
   - Important dates
   - Main conclusions

   Results are returned as structured JSON with page references where available.

4. **Desktop Interface** — Single-window JavaFX application with three tabbed sections (Document, RAG Chat, Extraction), CSS styling, and background task execution for responsive UI during AI operations.

## Architecture

The application runs as a single JVM process with no embedded web server:

```
+-------------------------------------------------------------------+
|                        JavaFX Desktop UI                          |
|  [Document] [RAG Chat] [Extraction]  (tabbed interface)           |
+-------------------------------------------------------------------+
|  DocumentService    RagService    ExtractionService               |
|  (PDFBox)           (ChatClient)  (ChatClient + Jackson)          |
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
- **Programmatic citations** — Page numbers and document references come from chunk metadata, never invented by the LLM

## Technologies

| Component | Version | Purpose |
|-----------|---------|---------|
| Java | 21 | Runtime language |
| Maven | 3.9.x | Build & dependency management |
| Spring Boot | 3.4.5 | Application context (no web server) |
| Spring AI | 1.0.0 | ChatClient, OpenAI-compatible Groq client, Transformers ONNX, SimpleVectorStore |
| JavaFX | 21 | Desktop UI |
| Apache PDFBox | 3.0.3 | PDF text extraction |
| Jackson | via Spring Boot | JSON parsing for extraction |
| JUnit 5 | 5.11.3 | Testing |

## Prerequisites

- **Java 21** JDK (e.g., `jdk-21.0.8`)
- **Maven** 3.9+
- **Groq API Key** (free tier available at https://console.groq.com)

### Hardware

The application runs comfortably on modest hardware (8 GB RAM or less) since LLM inference is offloaded to Groq and `all-MiniLM-L6-v2` ONNX embeddings are lightweight in-process.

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

1. **Document tab** — Click "Import PDF" to select a PDF file. The file will be processed, text extracted page by page, and chunks indexed into `SimpleVectorStore`.

2. **RAG Chat tab** — Type a question about the document and click "Send". The answer appears with source citations showing the document name and page number for each referenced passage.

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

1. **Document ingestion** — PDF text is extracted page by page using PDFBox. Text is divided into overlapping chunks (~1000 characters, ~150 character overlap). Each chunk carries metadata: source filename, page number, and chunk index.

2. **Indexing** — Each chunk is converted to a Spring AI `Document` with its metadata. The local `TransformersEmbeddingModel` (`all-MiniLM-L6-v2` ONNX) generates a 384-dimensional vector for each chunk. Documents and vectors are stored in Spring AI's `SimpleVectorStore`.

3. **Query** — The user's question is embedded using the same local `TransformersEmbeddingModel`.

4. **Retrieval** — Cosine similarity search in `SimpleVectorStore` finds the top-3 most relevant chunks against the query vector.

5. **Context construction** — Retrieved chunks are assembled into a context block with source attributions (document name, page number).

6. **Generation** — A system prompt instructs `llama-3.3-70b-versatile` to answer only from the supplied context, avoid inventing facts, and state when information is insufficient.

7. **Citations** — Source references are generated programmatically from chunk metadata — the LLM never invents page numbers or document names.

8. **Response** — The answer is returned with a list of source references (document, page, passage).

## Known Limitations

- **Single document at a time** — Importing a new PDF replaces the previous document's index (in-memory only, no persistence).
- **No OCR** — Scanned/image-only PDFs cannot be processed; only text-based PDFs are supported.
- **Embedding dimension fixed at 384** — Matches `all-MiniLM-L6-v2` ONNX default configuration.
- **No persistent storage** — Vector store is in-memory; data is lost when the application closes.
- **No user accounts or authentication** — Single-user desktop application by design.
- **No Word/Excel support** — PDF extraction only.
- **Chunking is character-based** — Not sentence-aware; chunks may split mid-sentence.

## Test Coverage

Unit and integration tests cover:
- `AiIntegrationTest` — Spring AI bean wiring (`TransformersEmbeddingModel`, `SimpleVectorStore`, `ChatService`), 384-dim ONNX vectors, and Groq chat completion (when `GROQ_API_KEY` is set)
- `DocumentServiceTest` — PDF extraction, chunking, page references, error handling
- `SemanticSearchServiceIntegrationTest` — Semantic retrieval with `SimpleVectorStore`, scores, metadata, and 384-dim embeddings
- `RagServiceIntegrationTest` — Grounded QA with citations, empty-question validation, and insufficient-info handling (live LLM assertions when `GROQ_API_KEY` is set)
- `ExtractionServiceIntegrationTest` — All 4 extraction categories, JSON DTO structure, empty/null handling (live LLM assertions when `GROQ_API_KEY` is set)
