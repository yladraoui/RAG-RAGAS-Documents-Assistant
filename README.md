# AI-Powered Document Assistant

An academic demonstration project showing semantic document retrieval and contextual information extraction using Retrieval-Augmented Generation (RAG). Built as a minimal Java desktop application that runs entirely on the local computer.

## Project Description

The AI-Powered Document Assistant is a small academic demonstration application that imports PDF documents, processes them into semantic chunks, and enables users to ask questions about the document content using RAG. It also supports structured information extraction from the document using a local LLM.

All AI inference runs locally via Ollama — no cloud APIs, no external vector databases, no user accounts, and no web server.

## Main Features

1. **PDF Import & Processing** — Extract text from PDF documents page by page using Apache PDFBox, with automatic chunking (configurable size/overlap) that preserves page references.

2. **RAG Question Answering** — Ask natural-language questions about the imported document. The system retrieves the top-3 most relevant chunks via semantic similarity search (EmbeddingGemma) and generates a grounded answer using Qwen3.5 0.8B, with programmatic citations referencing the source document and page numbers.

3. **Structured Information Extraction** — Extract information in four categories:
   - Key concepts and definitions
   - Technologies and tools mentioned
   - Important dates
   - Main conclusions

   Results are returned as structured JSON with page references where available.

4. **Desktop Interface** — Single-window JavaFX application with three tabbed sections (Document, RAG Chat, Extraction), CSS styling, background task execution for responsive UI during AI operations.

## Architecture

The application runs as a single JVM process with no embedded web server:

```
+---------------------------------------------------------------+
|                      JavaFX Desktop UI                        |
|  [Document] [RAG Chat] [Extraction]  (tabbed interface)       |
+---------------------------------------------------------------+
|  DocumentService   RagService   ExtractionService             |
|  (PDFBox)          (ChatClient)  (ChatClient + Jackson)       |
+---------------------------------------------------------------+
|  SemanticSearchService                                          |
|  (InMemoryVectorStore + Cosine Similarity)                      |
+---------------------------------------------------------------+
|  Spring AI: ChatClient + EmbeddingModel (Ollama)              |
+---------------------------------------------------------------+
|  Ollama (http://localhost:11434)                              |
|  Chat: qwen3.5:0.8b  |  Embedding: embeddinggemma (768 dim)   |
+---------------------------------------------------------------+
```

**Key design decisions:**
- **Spring Boot without web server** — `spring.main.web-application-type=none`, no `spring-boot-starter-web`
- **JavaFX + Spring in one JVM** — JavaFX `Application` bootstraps a Spring `AnnotationConfigApplicationContext` in `init()`, UI owns the FX thread, AI calls run on background threads
- **In-memory vector store** — Custom cosine-similarity vector store (no Qdrant, PostgreSQL, or other external DB)
- **Same embedding model for indexing and querying** — EmbeddingGemma used consistently for both document chunks and user queries
- **Programmatic citations** — Page numbers and document references come from chunk metadata, never invented by the LLM

## Technologies

| Component | Version | Purpose |
|-----------|---------|---------|
| Java | 21 | Runtime language |
| Maven | 3.9.x | Build & dependency management |
| Spring Boot | 3.4.5 | Application context (no web server) |
| Spring AI | 1.0.0 | LLM integration, ChatClient, EmbeddingModel |
| JavaFX | 21 | Desktop UI |
| Apache PDFBox | 3.0.3 | PDF text extraction |
| Jackson | via Spring Boot | JSON parsing for extraction |
| JUnit 5 | 5.11.3 | Testing |
| Ollama | local | Local AI inference server |

**AI Models (must be pre-installed in Ollama):**
- `qwen3.5:0.8b` — Chat/text generation (752 MB)
- `embeddinggemma:latest` — Text embeddings, 768 dimensions (622 MB)

## Prerequisites

- **Java 21** JDK (e.g., `jdk-21.0.8`)
- **Maven** 3.9+
- **Ollama** installed and running at `http://localhost:11434`
- **Ollama models** pre-pulled: `qwen3.5:0.8b` and `embeddinggemma`

### Hardware

The application is designed to run on modest hardware:
- Intel Core i5 or equivalent
- 8 GB RAM
- Windows 11 (also compatible with Linux/macOS)

## Ollama Installation & Model Setup

1. Install Ollama from https://ollama.com (if not already installed)
2. Start the Ollama server (runs automatically on installation on Windows)
3. Pull the required models:

```bash
ollama pull qwen3.5:0.8b
ollama pull embeddinggemma
```

4. Verify models are available:

```bash
curl http://localhost:11434/api/tags
```

## Maven Setup

```bash
# Verify Java 21 is used
$env:JAVA_HOME="C:\Program Files\Java\jdk-21.0.8_windows-x64_bin\jdk-21.0.8"

# Compile
mvn compile

# Run tests (note: Qwen inference is slow on limited hardware)
mvn test

# Package
mvn package

# Run the application
mvn exec:java
```

The `pom.xml` uses the Spring AI BOM (1.0.0) for dependency management and Spring Boot 3.4.5 for the application context.

## How to Run the Application

```powershell
# Set Java 21 as the active JDK
$env:JAVA_HOME="C:\Program Files\Java\jdk-21.0.8_windows-x64_bin\jdk-21.0.8"

# Compile
mvn compile

# Run
mvn exec:java
```

**Using the application:**

1. **Document tab** — Click "Import PDF" to select a PDF file. The file will be processed, text extracted page by page, and chunks indexed into the in-memory vector store.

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

2. **Indexing** — Each chunk is converted to a Spring AI `Document` with its metadata. The EmbeddingGemma model generates a 768-dimensional vector for each chunk. Documents and vectors are stored in an in-memory vector store.

3. **Query** — The user's question is embedded using the same EmbeddingGemma model.

4. **Retrieval** — Cosine similarity search finds the top-3 most relevant chunks against the query vector.

5. **Context construction** — Retrieved chunks are assembled into a context block with source attributions (document name, page number).

6. **Generation** — A system prompt instructs Qwen3.5 0.8B to answer only from the supplied context, avoid inventing facts, and state when information is insufficient. The question + context are sent to the model.

7. **Citations** — Source references are generated programmatically from chunk metadata — the LLM never invents page numbers or document names.

8. **Response** — The answer is returned with a list of source references (document, page, passage).

## Known Limitations

- **Single document at a time** — Importing a new PDF replaces the previous document's index (in-memory only, no persistence).
- **No OCR** — Scanned/image-only PDFs cannot be processed; only text-based PDFs are supported.
- **Qwen3.5 0.8B is small** — Answers may be brief or occasionally empty on limited hardware; retry may be needed.
- **Embedding dimension fixed at 768** — Matches EmbeddingGemma's default configuration.
- **No persistent storage** — Vector store is in-memory; data is lost when the application closes.
- **No user accounts or authentication** — Single-user desktop application by design.
- **No Word/Excel support** — PDF extraction only.
- **Chunking is character-based** — Not sentence-aware; chunks may split mid-sentence.

## Test Results

All 21 unit and integration tests pass (0 failures):
- `AiIntegrationTest` — Qwen chat + EmbeddingGemma 768-dim vectors
- `DocumentServiceTest` — PDF extraction, chunking, page references, error handling
- `SemanticSearchServiceIntegrationTest` — Semantic retrieval with scores and metadata
- `RagServiceIntegrationTest` — Grounded QA with citations, insufficient-info handling
- `ExtractionServiceIntegrationTest` — All 4 extraction categories, JSON parsing, malformed response handling