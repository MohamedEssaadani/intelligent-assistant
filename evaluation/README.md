# RAG evaluation with RAGAS

Measures faithfulness, answer relevancy, context precision and context recall of `POST /api/v1/chat`.

## Before you start
- Python 3.12
- `docker compose up -d`, Ollama running with `llama3.2` and `nomic-embed-text`
- The application running

## Run (PowerShell, from the project root)

```powershell
python -m venv evaluation\.venv
evaluation\.venv\Scripts\pip install -r evaluation\requirements.txt
evaluation\.venv\Scripts\python evaluation\evaluate.py --limit 2
evaluation\.venv\Scripts\python evaluation\evaluate.py --label baseline
```

Start with `--limit 2` to check the setup. A full run on a local model can take a long time.

## Reading the results
- The script ingests the `eval-*` sample documents. Other documents in the database can also be retrieved, so use a clean database for comparable runs.
- `llama3.2` is a small judge: treat scores as a way to compare two configurations, not as absolute quality. Set `JUDGE_MODEL` to use another Ollama model.
- `scored` shows how many questions got a score. Do not compare runs with many failures.
