#!/usr/bin/env python3
"""
RAGAS evaluation script for the AI-Powered Document Assistant.

This script evaluates the RAG pipeline using the RAGAS library. It ONLY uses
the application's REST API (no changes to Java code required):

  1. Creates sample documents (PDF + DOCX) with known content.
  2. Uploads them via POST /api/documents/import.
  3. For each question in evaluation/dataset.json, calls POST /api/rag/question
     to obtain answer + contexts + sources.
  4. Computes RAGAS metrics: faithfulness, answer_relevancy, context_precision,
     context_recall.
  5. Saves results to evaluation/results/report.json and prints a summary table.

The judge LLM is Groq (GROQ_API_KEY env var). Embeddings use a free local
model (sentence-transformers/all-MiniLM-L6-v2) for answer_relevancy.

Usage:
    python evaluation/evaluate.py [--limit N] [--base-url http://localhost:8080]

Prerequisites:
    pip install -r evaluation/requirements-eval.txt
    export GROQ_API_KEY="gsk_..."
    # Start the REST API (separate terminal):
    mvn exec:java -DmainClass=org.mql.documentassistant.web.RestApiApplication
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import time
import uuid
from pathlib import Path
from typing import Any

import requests
from dotenv import load_dotenv

BASE_DIR = Path(__file__).resolve().parent
DATASET_PATH = BASE_DIR / "dataset.json"
RESULTS_DIR = BASE_DIR / "results"
REPORT_PATH = RESULTS_DIR / "report.json"
DOCUMENTS_DIR = BASE_DIR / "documents"

DEFAULT_BASE_URL = "http://localhost:8080"
API_IMPORT = "/api/documents/import"
API_QUESTION = "/api/rag/question"

# ---------------------------------------------------------------------------
# Document content (must match ground_truths in dataset.json)
# ---------------------------------------------------------------------------

AI_OVERVIEW_PAGES = [
    "Artificial intelligence refers to systems that can perform tasks requiring "
    "human intelligence, such as learning, reasoning, problem-solving, and "
    "language understanding. AI is transforming industries from healthcare to "
    "finance by automating complex decision-making processes.",
    "Machine learning is a subset of AI that enables systems to learn from data "
    "and improve over time without explicit programming. Common machine learning "
    "algorithms include neural networks, decision trees, and support vector "
    "machines. Machine learning models are trained on large datasets to recognize "
    "patterns and make predictions on new data.",
]

RAG_GUIDE_PARAGRAPHS = [
    "RAG stands for Retrieval-Augmented Generation. It combines a retrieval "
    "system that finds relevant document chunks with a generation model that "
    "produces answers grounded in the retrieved context.",
    "Key benefits of RAG include reduced hallucinations, access to up-to-date "
    "information from documents, source citations for answers, and the ability "
    "to work with private documents without retraining the model. Because the "
    "answer is grounded in retrieved documents, the model is less likely to "
    "hallucinate facts.",
    "The RAG pipeline consists of document ingestion, chunking, embedding, "
    "vector storage, semantic search, context construction, LLM generation, "
    "and answer with citations. Each document is split into overlapping chunks, "
    "converted to vectors, and stored in a vector store for fast similarity "
    "search.",
    "RAG can work with private documents without retraining the model, as it "
    "retrieves relevant chunks at query time and grounds the LLM answer in the "
    "supplied context. This makes RAG suitable for enterprise use cases where "
    "data privacy is a concern.",
    "RAG provides source citations programmatically from chunk metadata such as "
    "document name and page number. The LLM never invents page numbers or "
    "document references, so every claim in the answer can be traced back to a "
    "specific source passage.",
]


def build_ai_overview_pdf(path: Path) -> None:
    """Create a multi-page PDF with AI overview content."""
    try:
        import fitz  # PyMuPDF
    except ImportError as exc:
        raise RuntimeError(
            "PyMuPDF (fitz) is required to create sample PDF. "
            "Install with: pip install PyMuPDF"
        ) from exc

    doc = fitz.open()
    for page_text in AI_OVERVIEW_PAGES:
        page = doc.new_page()
        page.insert_text((50, 100), page_text, fontsize=11)
    doc.save(str(path))
    doc.close()


def build_rag_guide_docx(path: Path) -> None:
    """Create a DOCX with RAG guide content (paragraphs in order)."""
    try:
        from docx import Document
        from docx.shared import Pt
    except ImportError as exc:
        raise RuntimeError(
            "python-docx is required to create sample DOCX. "
            "Install with: pip install python-docx"
        ) from exc

    document = Document()
    style = document.styles["Normal"]
    style.font.size = Pt(11)
    for para in RAG_GUIDE_PARAGRAPHS:
        document.add_paragraph(para)
    document.save(str(path))


# ---------------------------------------------------------------------------
# HTTP helpers (with retry + backoff for Groq 429 rate limits)
# ---------------------------------------------------------------------------

def retry_request(method: str, url: str, *, max_retries: int = 5, **kwargs) -> requests.Response:
    """Issue an HTTP request with exponential backoff on 429 rate-limit errors."""
    attempt = 0
    last_exc: Exception | None = None
    while True:
        attempt += 1
        try:
            resp = requests.request(method, url, timeout=120, **kwargs)
        except requests.RequestException as exc:
            last_exc = exc
            if attempt > max_retries:
                raise RuntimeError(f"Request failed after {max_retries} retries: {exc}") from exc
            sleep_for = min(2 ** attempt, 30)
            time.sleep(sleep_for)
            continue

        if resp.status_code == 429:
            if attempt > max_retries:
                raise RuntimeError(
                    f"Rate limited (429) after {max_retries} retries: {resp.text}"
                )
            retry_after = resp.headers.get("Retry-After")
            sleep_for = float(retry_after) if retry_after else min(2 ** attempt, 30)
            time.sleep(sleep_for)
            continue

        return resp


def upload_documents(base_url: str, documents: list[dict]) -> list[dict]:
    """Upload all sample documents via the REST API. Returns per-doc results."""
    files = []
    for doc in documents:
        file_path = DOCUMENTS_DIR / doc["path"]
        if not file_path.exists():
            raise FileNotFoundError(f"Sample document not found: {file_path}")
        files.append(
            ("files", (doc["filename"], open(file_path, "rb"), "application/octet-stream"))
        )

    try:
        resp = retry_request("POST", f"{base_url}{API_IMPORT}", files=files)
    finally:
        for _, (_, fh, _) in files:
            fh.close()

    if resp.status_code >= 400:
        raise RuntimeError(f"Document import failed: {resp.status_code} {resp.text}")
    body = resp.json()
    return body.get("results", [])


def ask_question(base_url: str, question: str, document_ids: list[str] | None = None) -> dict:
    """Ask a question via the REST API. Returns the parsed JSON response."""
    payload: dict[str, Any] = {"question": question}
    if document_ids:
        payload["documentIds"] = document_ids

    resp = retry_request(
        "POST",
        f"{base_url}{API_QUESTION}",
        json=payload,
        headers={"Content-Type": "application/json"},
    )
    if resp.status_code >= 400:
        raise RuntimeError(f"Question failed: {resp.status_code} {resp.text}")
    return resp.json()


# ---------------------------------------------------------------------------
# RAGAS evaluation
# ---------------------------------------------------------------------------

def load_ragas():
    """Import RAGAS and detect the major version API."""
    import ragas

    version = getattr(ragas, "__version__", "0.0.0")
    major = int(version.split(".")[0]) if version.split(".")[0].isdigit() else 0
    return ragas, major


def evaluate_with_ragas(
    records: list[dict],
    judge_llm,
    embeddings,
    ragas_module,
    ragas_major: int,
):
    """Run RAGAS evaluation compatible with both 0.x and 1.x APIs."""
    from datasets import Dataset
    from ragas.metrics import (
        answer_relevancy,
        context_precision,
        context_recall,
        faithfulness,
    )

    dataset = Dataset.from_list(records)
    metrics = [faithfulness, answer_relevancy, context_precision, context_recall]

    if ragas_major >= 1:
        result = ragas_module.evaluate(
            dataset,
            metrics=metrics,
            llm=judge_llm,
            embeddings=embeddings,
        )
    else:
        # RAGAS 0.x: set global LLM / embeddings before evaluate
        ragas_module.llm = judge_llm
        ragas_module.embeddings = embeddings
        result = ragas_module.evaluate(dataset, metrics=metrics)

    return result


def build_judge_llm():
    """Build a Groq-based judge LLM via langchain."""
    from langchain_groq import ChatGroq

    api_key = os.getenv("GROQ_API_KEY")
    if not api_key:
        raise RuntimeError("GROQ_API_KEY environment variable is required.")
    return ChatGroq(
        groq_api_key=api_key,
        model_name="llama-3.3-70b-versatile",
        temperature=0.0,
        max_retries=3,
    )


def build_embeddings():
    """Build a free local HuggingFace embedding model."""
    from langchain_huggingface import HuggingFaceEmbeddings

    return HuggingFaceEmbeddings(
        model_name="sentence-transformers/all-MiniLM-L6-v2",
        model_kwargs={"device": "cpu"},
    )


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------

def main() -> int:
    parser = argparse.ArgumentParser(description="RAGAS evaluation for Document Assistant")
    parser.add_argument(
        "--limit",
        type=int,
        default=0,
        help="Maximum number of questions to evaluate (0 = all).",
    )
    parser.add_argument(
        "--base-url",
        default=DEFAULT_BASE_URL,
        help=f"Base URL of the REST API (default: {DEFAULT_BASE_URL}).",
    )
    args = parser.parse_args()

    load_dotenv()

    RESULTS_DIR.mkdir(parents=True, exist_ok=True)

    # ------------------------------------------------------------------
    # 1. Load dataset
    # ------------------------------------------------------------------
    with open(DATASET_PATH, "r", encoding="utf-8") as f:
        dataset = json.load(f)

    docs_config = dataset.get("documents", [])
    questions = dataset.get("questions", [])
    if args.limit and args.limit > 0:
        questions = questions[: args.limit]

    if not docs_config:
        print("No documents configured in dataset.json.", file=sys.stderr)
        return 1
    if not questions:
        print("No questions configured in dataset.json.", file=sys.stderr)
        return 1

    # ------------------------------------------------------------------
    # 2. Create sample documents (idempotent)
    # ------------------------------------------------------------------
    DOCUMENTS_DIR.mkdir(parents=True, exist_ok=True)

    pdf_path = DOCUMENTS_DIR / "ai_overview.pdf"
    if not pdf_path.exists():
        print(f"Creating sample PDF: {pdf_path}")
        build_ai_overview_pdf(pdf_path)

    docx_path = DOCUMENTS_DIR / "rag_guide.docx"
    if not docx_path.exists():
        print(f"Creating sample DOCX: {docx_path}")
        build_rag_guide_docx(docx_path)

    # ------------------------------------------------------------------
    # 3. Upload documents via REST API
    # ------------------------------------------------------------------
    base_url = args.base_url.rstrip("/")
    print(f"Uploading documents to {base_url}{API_IMPORT} ...")
    import_results = upload_documents(base_url, docs_config)

    # Map filename -> documentId for scoping questions
    filename_to_id: dict[str, str] = {}
    for res in import_results:
        if res.get("status") == "ok":
            filename_to_id[res["filename"]] = res.get("documentId")
        else:
            print(
                f"Warning: import failed for {res.get('filename')}: "
                f"{res.get('error')}",
                file=sys.stderr,
            )

    # ------------------------------------------------------------------
    # 4. Ask questions and collect RAGAS records
    # ------------------------------------------------------------------
    print(f"Running {len(questions)} questions ...")
    records: list[dict] = []
    per_question: list[dict] = []

    for q in questions:
        qid = q["id"]
        question = q["question"]
        ground_truth = q["ground_truth"]

        # Resolve document ids for this question (default: all documents)
        doc_ids = q.get("document_ids") or []
        resolved_ids = [filename_to_id.get(d) for d in doc_ids if d in filename_to_id]
        resolved_ids = [i for i in resolved_ids if i]
        if not resolved_ids and filename_to_id:
            # Scope to no specific docs => all documents (pass empty / omit)
            resolved_ids = None

        try:
            response = ask_question(base_url, question, resolved_ids)
        except Exception as exc:  # noqa: BLE001
            print(f"Error on question {qid}: {exc}", file=sys.stderr)
            continue

        answer = response.get("answer", "")
        contexts = response.get("contexts", []) or []

        records.append(
            {
                "question": question,
                "ground_truth": ground_truth,
                "answer": answer,
                "contexts": contexts,
            }
        )
        per_question.append(
            {
                "id": qid,
                "question": question,
                "ground_truth": ground_truth,
                "answer": answer,
                "num_contexts": len(contexts),
                "num_sources": len(response.get("sources", []) or []),
            }
        )
        print(f"  [{qid}] contexts={len(contexts)} sources={len(response.get('sources', []) or [])}")

    if not records:
        print("No successful question responses. Aborting evaluation.", file=sys.stderr)
        return 1

    # ------------------------------------------------------------------
    # 5. RAGAS evaluation
    # ------------------------------------------------------------------
    print("Computing RAGAS metrics ...")
    ragas_module, ragas_major = load_ragas()
    judge_llm = build_judge_llm()
    embeddings = build_embeddings()

    result = evaluate_with_ragas(records, judge_llm, embeddings, ragas_module, ragas_major)

    # ------------------------------------------------------------------
    # 6. Save report
    # ------------------------------------------------------------------
    result_dict: dict[str, Any]
    if hasattr(result, "to_pandas"):
        df = result.to_pandas()
        result_dict = df.to_dict(orient="list")
    else:
        result_dict = dict(result)

    report: dict[str, Any] = {
        "base_url": base_url,
        "num_questions": len(records),
        "metrics": result_dict,
        "per_question": per_question,
    }

    REPORT_PATH.parent.mkdir(parents=True, exist_ok=True)
    with open(REPORT_PATH, "w", encoding="utf-8") as f:
        json.dump(report, f, indent=2)

    # ------------------------------------------------------------------
    # 7. Print summary table
    # ------------------------------------------------------------------
    print("\n=== RAGAS Evaluation Summary ===")
    print(f"Questions evaluated: {len(records)}")
    print(f"Base URL: {base_url}")
    print()
    print(f"{'Metric':<24} {'Score':>8}")
    print("-" * 34)
    metric_order = ["faithfulness", "answer_relevancy", "context_precision", "context_recall"]
    for metric in metric_order:
        values = result_dict.get(metric, [])
        if values:
            avg = sum(float(v) for v in values) / len(values)
            print(f"{metric:<24} {avg:>8.4f}")
        else:
            print(f"{metric:<24} {'N/A':>8}")
    print()
    print(f"Report saved to: {REPORT_PATH}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
