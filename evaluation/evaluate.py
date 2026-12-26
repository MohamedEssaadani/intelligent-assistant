"""Scores the RAG chat with RAGAS. The Spring application must be running.

Usage: python evaluate.py [--label baseline] [--limit 3]
"""
import argparse
import asyncio
import json
import math
import os
from datetime import datetime
from pathlib import Path

import instructor
import requests
from openai import AsyncOpenAI
from ragas.embeddings.openai_provider import OpenAIEmbeddings
from ragas.llms import llm_factory
from ragas.metrics.collections import AnswerRelevancy, ContextPrecision, ContextRecall, Faithfulness

HERE = Path(__file__).parent
APP_URL = os.getenv("APP_URL", "http://localhost:8080")
OLLAMA_URL = os.getenv("OLLAMA_BASE_URL", "http://localhost:11434").rstrip("/") + "/v1"
JUDGE_MODEL = os.getenv("JUDGE_MODEL", "llama3.2")
EMBEDDING_MODEL = os.getenv("OLLAMA_EMBEDDING_MODEL", "nomic-embed-text")
# Must match the application's RAG_DEFAULT_TOP_K, so both calls retrieve the same chunks.
TOP_K = int(os.getenv("RAG_DEFAULT_TOP_K", "4"))


def load(name):
    return json.loads((HERE / name).read_text(encoding="utf-8"))


def ingest_documents():
    for document in load("documents.json"):
        requests.post(f"{APP_URL}/api/v1/documents", json=document, timeout=120).raise_for_status()


def ask(question):
    search = requests.get(f"{APP_URL}/api/v1/documents/search",
                          params={"query": question, "topK": TOP_K, "fullContent": "true"}, timeout=120)
    search.raise_for_status()
    chat = requests.post(f"{APP_URL}/api/v1/chat", json={"message": question}, timeout=600)
    chat.raise_for_status()
    return [hit["content"] for hit in search.json()], chat.json()["answer"]


async def score(metrics, sample):
    scores = {}
    for name, (metric, fields) in metrics.items():
        try:
            result = await metric.ascore(**{field: sample[field] for field in fields})
            value = float(result.value)
            scores[name] = None if math.isnan(value) else value
        except Exception as error:  # a small local judge can return unusable output
            print(f"  {name} failed: {type(error).__name__}: {error}")
            scores[name] = None
    return scores


async def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--label", default="run", help="name of the configuration being measured")
    parser.add_argument("--limit", type=int, help="only score the first N questions")
    args = parser.parse_args()

    client = AsyncOpenAI(base_url=OLLAMA_URL, api_key="ollama")
    # Constrains the output to the schema; small local models otherwise often echo the schema itself.
    llm = llm_factory(JUDGE_MODEL, client=client, mode=instructor.Mode.JSON_SCHEMA)
    embeddings = OpenAIEmbeddings(client=client, model=EMBEDDING_MODEL)
    metrics = {
        "faithfulness": (Faithfulness(llm=llm), ["user_input", "response", "retrieved_contexts"]),
        "answer_relevancy": (AnswerRelevancy(llm=llm, embeddings=embeddings), ["user_input", "response"]),
        "context_precision": (ContextPrecision(llm=llm), ["user_input", "reference", "retrieved_contexts"]),
        "context_recall": (ContextRecall(llm=llm), ["user_input", "retrieved_contexts", "reference"]),
    }

    ingest_documents()
    rows = []
    for number, item in enumerate(load("questions.json")[: args.limit], start=1):
        print(f"{number}. {item['question']}")
        contexts, answer = ask(item["question"])
        sample = {"user_input": item["question"], "reference": item["reference"],
                  "retrieved_contexts": contexts, "response": answer}
        # RAGAS rejects empty contexts, so a retrieval miss is recorded as zero.
        scores = await score(metrics, sample) if contexts else dict.fromkeys(metrics, 0.0)
        rows.append({**sample, "scores": scores})

    summary = {}
    for name in metrics:
        values = [row["scores"][name] for row in rows if row["scores"][name] is not None]
        summary[name] = {"mean": round(sum(values) / len(values), 3) if values else None,
                         "scored": len(values), "total": len(rows)}

    results = HERE / "results"
    results.mkdir(exist_ok=True)
    path = results / f"{datetime.now():%Y%m%d-%H%M%S}-{args.label}.json"
    path.write_text(json.dumps({"label": args.label, "judge": JUDGE_MODEL, "top_k": TOP_K,
                                "summary": summary, "rows": rows}, indent=2), encoding="utf-8")
    print(json.dumps(summary, indent=2))
    print(f"Saved to {path}")


if __name__ == "__main__":
    asyncio.run(main())
