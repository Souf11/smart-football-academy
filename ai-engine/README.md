# Smart Football Academy AI Engine

Python FastAPI worker that consumes `analysis.requested` jobs from RabbitMQ (`sfa.analysis.requests`), downloads the video from MinIO (`sfa-videos`), follows every visible player, measures their movement, and publishes v1 `analysis.completed` / `analysis.failed` events to `sfa.analysis.events`.

The worker idempotently declares the topic exchange (`sfa.analysis.events`), the dead-letter exchange (`sfa.analysis.dead`), the request dead-letter queue (`sfa.analysis.requests.dead`), and the `analysis.requested` binding on startup.

## How a video is analysed

1. **Detect** (`pipelines/detector.py`): a YOLO11n model fine-tuned on football footage finds `player` and `ball`. Large frames are cut into tiles so distant players stay visible to the model.
2. **Follow the camera** (`pipelines/geometry.py`): the movement between two frames is estimated from the background, so a panning camera is not mistaken for a running player.
3. **Track** (`pipelines/tracker.py`): detections are linked by expected position and shirt colour, then broken tracks are joined.
4. **Split the teams** (`pipelines/teams.py`): by shirt colour. Goalkeepers, referees and unclear shirts stay ungrouped.
5. **Measure** (`pipelines/metrics.py`, `pipelines/ball.py`): positions are converted to metres with the four pitch corners marked by the coach, smoothed, then summed.

A metric that cannot be measured is `null`; it is never replaced by a default or an estimate:

| Metric | Measured when |
| --- | --- |
| Distance, speeds, sprints, high-intensity running, heat map | The pitch corners were marked |
| Team possession | The ball is found in at least 40% of the frames and is controlled for at least 8 seconds |
| Passes, shots | Never, this version does not detect them |

Players are not recognised by name. Staff link each tracked player to a team member in the web application before publishing a report.

For the best result, film from a fixed, high position with as much of the pitch in view as possible. A cut or a change of camera inside the video breaks the calibration.

## Settings

| Variable | Default | Purpose |
| --- | --- | --- |
| `YOLO_WEIGHTS_PATH` | `models/sfa-players-v1.pt` | Detection model |
| `INFERENCE_DEVICE` | automatic | `cpu`, `cuda` or `mps` |
| `SAMPLE_FPS` | `5` | Frames analysed per second of video |
| `DETECTION_CONFIDENCE` | `0.25` | Lowest accepted detection score |
| `MAX_PROCESSING_SECONDS` | `5400` | Reading stops after this time and the covered part is reported in `analysedSeconds` |

Keep `MAX_PROCESSING_SECONDS` below the result timeout of video-service. Full matches need a GPU.

The bundled model was trained on TeamTrack football clips and COCO photos. It is a work in progress: training stopped after 12 of 14 epochs and its accuracy in the full pipeline has not been measured yet. Ultralytics YOLO is licensed under AGPL-3.0; check that this suits your distribution before a commercial release.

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
ruff check .
pytest tests/
```
