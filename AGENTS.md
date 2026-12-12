# AGENTS.md — AI-Powered Document Assistant (Groq project)

Single source of truth for AI agents working on this repository. Updated after every task.

## 1. Project overview

AI-Powered Document Assistant — an academic RAG demonstration built as a JavaFX desktop application (single JVM, no embedded web server).

Today the app:
- Imports ONE PDF at a time (Apache PDFBox), extracts text page by page, chunks it with page references, indexes chunks into Spring AI `SimpleVectorStore` backed by local in-process ONNX embeddings (`all-MiniLM-L6-v2`, 384 dims).
- Answers natural-language questions about the document via RAG: semantic similarity search (top-3 chunks) → context built from retrieved chunks → Groq LLM (`llama-3.3-70b-versatile` via Spring AI OpenAI-compatible `ChatClient`) → grounded answer with programmatic source citations (document + page).
- Supports structured information extraction (key concepts, technologies, important dates, main conclusions) as JSON.
- UI: JavaFX with Document / RAG Chat / Extraction tabs. Groq API key set via UI or `GROQ_API_KEY` env var.

Known limitations (roadmap addresses them): single document at a time, PDF only, no OCR, character-based chunking, in-memory only, no persistent storage, no auth.

## 2. Tech stack, folder structure, install / run / test

Tech stack:
- Java 21, Maven 3.9+
- Spring Boot 3.4.5 (`spring.main.web-application-type=none`, no `spring-boot-starter-web`)
- Spring AI 1.0.0: `spring-ai-starter-model-openai` (Groq), `spring-ai-starter-model-transformers` (ONNX embeddings), `spring-ai-vector-store` (`SimpleVectorStore`)
- JavaFX 21 (desktop UI)
- Apache PDFBox 3.0.3 (PDF extraction)
- Jackson (JSON for extraction)
- JUnit 5 (5.11.3) + Spring Boot test support

Folder structure:
```
src/main/java/org/mql/documentassistant/
  MainApp.java                      — JavaFX entry point
  DocumentAssistantApp.java         — JavaFX Application, boots Spring context
  config/AppConfig.java             — Spring config: ChatClient bean, SimpleVectorStore bean, component scan
  ui/MainView.java                  — JavaFX view (Document / RAG Chat / Extraction tabs)
  service/                          — business services
    DocumentService.java            — PDF import + chunking (single PDF, page-referenced chunks)
    RagService.java                 — RAG Q&A, prompt building, citations
    SemanticSearchService.java      — SimpleVectorStore indexing + similarity search
    ChatService.java                — Groq ChatClient wrapper, API key at runtime
    EmbeddingService.java           — local ONNX embedding wrapper
    ExtractionService.java          — structured JSON extraction via LLM
    SourceReference.java, RagResponse.java, DocumentImportResult.java, DocumentImportException.java
  model/DocumentChunk.java          — chunk + source metadata (file, page, index)
  model/extraction/*                — extraction DTOs + category enum
src/main/resources/
  application.properties            — chunk size/overlap, Groq base url, model, transformers embeddings
  style.css                         — JavaFX styling
src/test/java/org/mql/documentassistant/
  DocumentServiceTest.java, AiIntegrationTest.java, RagServiceIntegrationTest.java,
  SemanticSearchServiceIntegrationTest.java, SemanticSearchServiceDemoTest.java,
  ExtractionServiceIntegrationTest.java
document-assistant-presentation.pdf — sample PDF for manual testing
pom.xml                             — Maven build
README.md                           — user-facing documentation
```

Install / run / test:
```powershell
# Use Java 21
$env:JAVA_HOME="C:\Program Files\Java\jdk-21.0.8_windows-x64_bin\jdk-21.0.8"
# Groq API key (free tier: https://console.groq.com/keys)
$env:GROQ_API_KEY="gsk_..."
# Compile
mvn clean compile
# Run tests (Groq LLM tests need GROQ_API_KEY set)
mvn test
# Package
mvn package
# Run the desktop app
mvn exec:java
```
Secrets: only `GROQ_API_KEY` in environment variables. Never commit `.env`.

## 3. Architecture summary — how a question is answered

```
JavaFX UI (MainView)
  -> RagService.answer(question)
       -> SemanticSearchService.search(question, topK=3)
            -> SimpleVectorStore similarity search (local ONNX embeddings)
       -> buildContext(results)  [document name, page, chunk text]
       -> ChatService.getChatClient().prompt().user(systemPrompt + context + question).call()
       -> Groq Cloud API (llama-3.3-70b-versatile)
  -> RagResponse(answer, sources, context)  [sources from chunk metadata]
```

Ingestion path (single PDF today):
`DocumentService.importPdf(file)` → PDFBox page text → overlapping character chunks → `DocumentChunk` (content, sourceFilename, pageNumber, chunkIndex) → `DocumentImportResult` → `SemanticSearchService.indexDocuments(chunks)` → `SimpleVectorStore`.

Business code currently depends on the concrete `DocumentService` (PDFBox) directly — to be refactored behind a `DocumentLoader` abstraction (T1).

## 4. Conventions

- Language: Java 21. Code, comments, commit messages in English.
- SOLID: small focused classes, single responsibility, Open/Closed (extension via new classes, not modification), Dependency Inversion (depend on interfaces), Interface Segregation.
- Dependency injection: constructor injection; Spring `@Service`/`@Component`/`@Configuration`; business logic never instantiates concrete implementations directly.
- One task = one prompt = one commit. Conventional Commits: `feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`.
- Tests: JUnit 5. Every new class gets unit tests. Tests must not require network/Groq unless explicitly integration tests guarded by `GROQ_API_KEY`.
- Secrets only in environment variables (`GROQ_API_KEY`). Never commit `.env` or keys.
- Error handling: explicit, typed exceptions mapped to user-facing messages / HTTP-style status codes (400, 413, 415, 422).
- PDF/DOCX text extraction: preserve reading order; page number when available.

## 5. Git rules

- One commit per task, Conventional Commits format.
- Run tests before every commit.
- Update AGENTS.md checklist + handoff notes in the same commit as the task.
- Never commit unless explicitly asked (except WIP on token exhaustion).

## 6. Roadmap / Progress

- [x] T1 Document loader abstraction (refactor PDF)
- [x] T2 DOCX support
- [x] T3 File type validation and error handling
- [x] T4 Document model and multi-document storage
- [x] T5 Multi-upload endpoint/UI
- [x] T6 Per-document chunking with source metadata
- [x] T7 Retrieval across multiple documents (respect Groq token/rate limits)
- [x] T8 Answers with source citations
- [x] T9 Document management (list, select, delete)
- [x] T10 Tests, README update, final cleanup
- [x] T11 Expose retrieved contexts in the API response (needed by RAGAS)
- [x] T12 RAGAS evaluation (separate Python script)

## Handoff notes

**T1 (done): Document loader abstraction.**
- Done: Introduced `DocumentLoader` interface (`supports(extension)`, `load(file) -> LoadedDocument`), `LoadedDocument` record (filename, type, pageCount, text, per-page pages), `DocumentLoaderRegistry` interface + `DefaultDocumentLoaderRegistry` (Spring-injects all `DocumentLoader` beans — Open/Closed), `PdfDocumentLoader` (PDFBox, moved from `DocumentService`), and refactored `DocumentService` to depend on `DocumentLoaderRegistry` while keeping chunking + page-referenced chunks. Behavior identical for PDF.
- Tests: updated `DocumentServiceTest`, `RagServiceIntegrationTest`, `SemanticSearchServiceDemoTest`, `SemanticSearchServiceIntegrationTest`, `ExtractionServiceIntegrationTest` to build `DocumentService` with `DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader()))`.
- Verified: `mvn test` → 24 run, 0 failures, 0 errors, 7 skipped (Groq-gated).

**T2 (done): DOCX support.**
- Done: Added Apache POI `poi-ooxml` dependency; implemented `DocxLoader` extracting paragraphs + tables in document order via `XWPFDocument.getBodyElements()`; registered it as a Spring bean (picked up automatically by `DefaultDocumentLoaderRegistry` — no changes to `PdfDocumentLoader` or business logic). DOCX reports `pageCount=null` (no fixed page model) with a single pseudo-page chunk reference.
- Tests: new `DocxLoaderTest` with a programmatically built sample .docx (paragraphs + table), covering supports, load content/type, registry routing for .docx/.pdf, unsupported-type rejection, and missing-file handling.
- Verified: `mvn test` → 30 run, 0 failures, 0 errors, 7 skipped (Groq-gated).

**T3 (done): File type validation and error handling.**
- Done: Introduced `DocumentException` base (status code + user-facing message), refactored `DocumentImportException` to extend it (400), and added `UnsupportedFileTypeException` (415), `FileTooLargeException` (413), `EmptyDocumentException` (422, extends DocumentImportException), `CorruptedFileException` (400). Implemented `DocumentValidator` checking extension AND content type (magic bytes: %PDF / PK ZIP), configurable max file size (default 10 MB) and max files per upload (default 5). Wired validator into `DocumentService.importPdf`; loaders now throw `EmptyDocumentException` when no extractable text. Added `document.max-file-size`, `document.max-files`, `document.allowed-types` to application.properties.
- Tests: new `DocumentValidatorTest` (12 tests) covering valid pdf/docx, case-insensitive extensions, unsupported extension, content-type mismatch, oversized file, empty file, missing file, null file, too many files, up-to-max files, and per-file list validation; updated `DocumentServiceTest` to expect the specific new exception types.
- Verified: `mvn test` → 42 run, 0 failures, 0 errors, 7 skipped (Groq-gated).

**T4 (done): Document model and multi-document storage.**
- Done: Created `Document` model (id UUID, filename, type, text, size, uploadedAt), `DocumentRepository` interface, `InMemoryDocumentRepository` implementation (ConcurrentHashMap). Renamed existing `DocumentService` (import/chunking) to `DocumentIngestionService` and created a new CRUD `DocumentService` (add/get/list/remove/findByFilename) depending on `DocumentRepository`. Wired both into Spring; `MainView`/`DocumentAssistantApp` now use `DocumentIngestionService` for import.
- Tests: new `DocumentIngestionServiceTest` (ingestion, renamed from DocumentServiceTest), new `DocumentServiceTest` (CRUD over InMemoryDocumentRepository). Verified: `mvn test` → 50 run, 0 failures, 0 errors, 7 skipped (Groq-gated).

**T5 (done): Multi-file upload.**
- Done: `DocumentIngestionService` gained a generic `importDocument(File)` (PDF or DOCX) with `importPdf` delegating after a PDF extension check; `SemanticSearchService.indexDocuments` now accumulates chunks across documents instead of replacing. `MainView` upload uses a multi-select `FileChooser` accepting `.pdf,.docx`, validates + ingests + stores each file independently via `DocumentService`, indexes chunks, and reports per-file success/error results (one bad file doesn't block the others). `DocumentAssistantApp` injects both services.
- Tests: new `MultiFileUploadTest` (7 tests) covering pdf+docx together, one-bad-file-doesn't-block-others, unsupported type (415), oversized file (413), empty file (422), missing file (400), and content-type mismatch (415).
- Verified: `mvn test` → 57 run, 0 failures, 0 errors, 7 skipped (Groq-gated).

**T6 (done): Chunking with source metadata.**
- Done: Introduced `Chunker` interface (`chunk(text, filename, pageNumber) -> List<DocumentChunk>`) and `DefaultChunker` (configurable chunk size/overlap, sentence-boundary-aware splitting). `DocumentChunk` now carries `documentId` (nullable until assigned) plus filename, page number, chunk index, and an `assignedTo(id)` helper. `DocumentIngestionService` delegates chunking to `Chunker` (per-page, preserving page numbers). Added `ChunkRepository`/`InMemoryChunkRepository` and wired `DocumentService.storeChunks`/`chunksFor`/`remove` (chunks removed with their document). `SemanticSearchService.indexDocuments` stores `documentId` in chunk metadata, tracks per-document Spring AI doc ids, and gained `removeDocumentChunks(UUID)`; search guards on a global indexed-id list.
- Tests: updated ingestion/semantic/Rag/Extraction/multi-upload tests for the new constructor (with `Chunker`) and record accessors; `DocumentServiceTest` adds chunk store/remove coverage; `DocumentChunk` is now a record.
- Verified: `mvn test` → 58 run, 0 failures, 0 errors, 7 skipped (Groq-gated).
- Next: T7 retrieval across documents (Retriever interface, top-K with char/token budget, Groq 429 retry with backoff).
- Known issue: `MainView` still tracks a single combined `importedDocumentText`; per-document extraction/selection comes in T8/T9.

**T7 (done): Retrieval across documents (Groq limits).**
- Done: Introduced `Retriever` interface (`retrieve(query, topK, maxContextChars) -> List<SearchResult>`) in `org.mql.documentassistant.service`. `DefaultRetriever` wraps `SemanticSearchService` (semantic similarity via ONNX embeddings) and applies a character budget: chunks are taken in relevance order until adding another would exceed `maxContextChars`. `RagService` now depends on `Retriever` instead of calling `SemanticSearchService.search` directly, with configurable `TOP_K=3` and `MAX_CONTEXT_CHARS=4000`. `ChatService.sendPrompt` retries Groq 429 (rate limit) errors with exponential backoff (2^attempt * 1000ms, max 3 retries); non-rate-limit exceptions propagate unchanged.
- Tests: new `DefaultRetrieverTest` (8 tests: char budget, first-chunk-always-included, empty results, top-K limit, empty/null query, invalid parameters, multi-chunk budget, metadata preservation) and new `ChatServiceTest` (5 tests: retry-on-429-then-succeed, throw-after-max-retries, no-retry-on-non-429, first-attempt-success, 429 detection).
- Verified: `mvn test` → 71 run, 0 failures, 0 errors, 7 skipped (Groq-gated).
- Next: T8 answers with source citations (partially implemented — RagService already builds SourceReference list; formalize tests), T9 document management (list/select/delete UI), T10 tests/README/cleanup.
- Known issue: `MainView` still tracks a single combined `importedDocumentText` for extraction; per-document extraction/selection comes in T8/T9.

**T8 (done): Answers with source citations.**
- Done: `RagService` already built `SourceReference` list (filename + page + chunk index + passage) from chunk metadata and returned it in `RagResponse`; system prompt already instructs the LLM to answer only from context and state when information is insufficient. `MainView` already displays sources in the RAG chat section via `formatSources()`.
- Tests: new `RagServiceTest` (8 tests: sources contain filename/page/chunk/passage, multiple sources, empty results with fallback message, empty question rejection, missing API key rejection, empty-model-answer fallback, toPlainText markdown stripping, context includes source metadata).
- Verified: `mvn test` → 79 run, 0 failures, 0 errors, 7 skipped (Groq-gated).
- Next: T9 document management (list/select/delete UI), T10 tests/README/cleanup.
- Known issue: `MainView` still tracks a single combined `importedDocumentText` for extraction; per-document extraction/selection comes in T9/T10.

**T9 (done): Document management (list, select, delete).**
- Done: Added document filtering to `SemanticSearchService.search(String, int, Set<UUID>)` — results are filtered by document id when a non-empty set is provided. Updated `Retriever` interface with a 4-arg `retrieve(query, topK, maxContextChars, documentIds)` and `DefaultRetriever` delegates to the filtered search. `RagService` tracks `selectedDocumentIds` with `selectDocuments(Set<UUID>)`, `selectAllDocuments()`, and `getSelectedDocumentIds()` methods; `answer()` passes the selected ids to the retriever (null = all documents). `MainView` gained a document list panel with per-document checkboxes, Select All/Select None buttons, per-document Delete buttons (removes from `DocumentService`, `SemanticSearchService`, and UI), and the list refreshes after import/delete. Selection changes propagate to `RagService` for scoped RAG queries.
- Tests: new `RagServiceDocumentSelectionTest` (5 tests: scoped retrieval, select all, immutable copy, no selection, empty selection) and 3 new `DefaultRetrieverTest` document-filter tests (filters by doc ids, null doc ids, empty doc ids).
- Verified: `mvn test` → 87 run, 0 failures, 0 errors, 7 skipped (Groq-gated).
- Next: T10 tests, README update, final cleanup.
- Known issue: `MainView` still tracks a single combined `importedDocumentText` for extraction; per-document extraction/selection comes in T10.

**T10 (done): Tests, README update, final cleanup.**
- Done: Ran full test suite → 89 run, 0 failures, 0 errors, 7 skipped (Groq-gated). Updated README.md with multi-document features (PDF + DOCX, document management, citations), limits table (file size, max files, top-K, context chars, retries), setup (GROQ_API_KEY), usage examples, and full test coverage listing. Created .gitignore to exclude `target/`, `*.class`, IDE files, `.env`. All roadmap tasks T1–T10 complete.
- Verified: `mvn test` → 89 run, 0 failures, 0 errors, 7 skipped (Groq-gated).

**T11 (done): Expose retrieved contexts in the API response (needed by RAGAS).**
- Done: Added `List<String> contexts` field to `RagResponse` record (4th component, backward compatible — existing `answer`, `sources`, `context` fields unchanged). `RagService.answer()` now populates `contexts` with the retrieved chunk texts actually sent to the LLM (empty list when no results). Existing fields unchanged.
- Tests: added 2 tests to `RagServiceTest`: `contextsMatchRetrievedChunks` (contexts equals the retrieved chunk texts) and `contextsEmptyWhenNoResults`.
- Verified: `mvn test` → 89 run, 0 failures, 0 errors, 7 skipped (Groq-gated).

**T12 (done): RAGAS evaluation (separate Python script).**
- Done: Added `spring-boot-starter-web` dependency and a standalone `RestApiApplication` (WebApplicationType.SERVLET) that exposes two REST endpoints over the existing services, leaving the desktop app (`WebApplicationType.NONE`) unchanged:
  - `POST /api/documents/import` — multipart file upload, returns per-file results with documentId/pageCount/chunkCount/error.
  - `POST /api/rag/question` — JSON body {question, documentIds?}, returns RagResponse (answer, sources, context, contexts).
- Created `/evaluation` with:
  - `requirements-eval.txt` — requests, ragas, datasets, langchain-groq, langchain-huggingface, python-docx, PyMuPDF, python-dotenv.
  - `dataset.json` — 2 sample documents (ai_overview.pdf, rag_guide.docx) + 15 questions with ground truths (including negative/out-of-document and cross-document questions).
  - `evaluate.py` — creates sample documents, uploads via REST API, runs each question, computes RAGAS metrics (faithfulness, answer_relevancy, context_precision, context_recall), uses Groq as judge LLM (GROQ_API_KEY) + local HuggingFace embeddings (all-MiniLM-L6-v2), retries with backoff on 429, supports `--limit N` and `--base-url`, saves `evaluation/results/report.json` and prints a summary table.
  - `documents/` and `results/` directories.
- Tests: `mvn test` → 89 run, 0 failures, 0 errors, 7 skipped (Groq-gated). T12 is NOT part of the unit test suite (uses real LLM calls, run manually).
- All roadmap tasks T1–T12 complete.
