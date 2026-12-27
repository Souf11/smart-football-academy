# Smart Football Academy AI Engine

Python FastAPI + OpenCV/YOLOv8 worker that consumes `analysis.requested` jobs from RabbitMQ (`sfa.analysis.requests`), downloads raw videos from MinIO (`sfa-videos`), extracts player tracking & pitch KPIs, and publishes v1 `analysis.completed` / `analysis.failed` events back to `sfa.analysis.events`.

The worker idempotently declares the topic exchange (`sfa.analysis.events`), the dead-letter exchange (`sfa.analysis.dead`), the request dead-letter queue (`sfa.analysis.requests.dead`), and the `analysis.requested` binding on startup.

## Endpoints

- `GET /health` — liveness probe
- `GET /ready` — readiness & RabbitMQ worker connection status
- `GET /metrics` — Prometheus metrics

## Local development

```powershell
cd ai-engine
pip install -r requirements.txt
uvicorn app.api.main:app --host 0.0.0.0 --port 8000
```

Run tests (with worker disabled automatically by test settings):

```powershell
pytest tests/
```
