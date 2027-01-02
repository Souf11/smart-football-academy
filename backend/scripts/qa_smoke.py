"""Live QA smoke tests for a running Smart Football Academy Docker Compose stack.

Usage (from repository root):
    python backend/scripts/qa_smoke.py
"""

from __future__ import annotations

import json
import sys
import urllib.error
import urllib.request

CHECKS: list[tuple[str, bool, str]] = []


def record(name: str, ok: bool, detail: str) -> None:
    CHECKS.append((name, ok, detail))
    status = "PASS" if ok else "FAIL"
    print(f"[{status}] {name}: {detail}")


def http_get(url: str, timeout: int = 5) -> tuple[int, str]:
    try:
        with urllib.request.urlopen(url, timeout=timeout) as resp:
            return resp.status, resp.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as exc:
        return exc.code, exc.read().decode("utf-8", "replace")
    except Exception as exc:
        return 0, str(exc)


def http_post_json(url: str, payload: dict, timeout: int = 5) -> tuple[int, str]:
    data = json.dumps(payload).encode("utf-8")
    req = urllib.request.Request(
        url, data=data, method="POST", headers={"Content-Type": "application/json"}
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, resp.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as exc:
        return exc.code, exc.read().decode("utf-8", "replace")
    except Exception as exc:
        return 0, str(exc)


def main() -> int:
    # 1. Frontend & Mobile web origins + Angular/Ionic root shell
    for name, url in [
        ("Frontend web (4200)", "http://localhost:4200/"),
        ("Mobile web (8100)", "http://localhost:8100/"),
    ]:
        code, body = http_get(url)
        record(name, code == 200 and "<html" in body.lower() and "smart football" in body.lower(), f"HTTP {code}")

    # 2. API Gateway auth config & issuer contract
    code, body = http_get("http://localhost:8080/api/v1/auth/config")
    gateway_issuer = ""
    ok = False
    if code == 200:
        cfg = json.loads(body)
        gateway_issuer = cfg.get("issuer", "")
        ok = (
            bool(gateway_issuer)
            and cfg.get("pkce") == "S256"
            and cfg.get("webClientId") == "sfa-frontend"
            and cfg.get("mobileClientId") == "sfa-mobile"
        )
    record("Gateway /auth/config contract", ok, f"HTTP {code}, issuer={gateway_issuer}")

    # 3. Gateway rejects unauthenticated access across every protected service route
    for route in [
        "/api/v1/players",
        "/api/v1/teams",
        "/api/v1/trainings",
        "/api/v1/matches",
        "/api/v1/payments",
        "/api/v1/videos",
        "/api/v1/analytics/reports",
        "/api/v1/notifications",
        "/api/v1/invitations",
    ]:
        code, _ = http_get(f"http://localhost:8080{route}")
        record(f"Gateway 401 guard {route}", code == 401, f"HTTP {code}")

    # 4. Keycloak OIDC discovery matches gateway issuer
    code, body = http_get(
        "http://localhost:8081/realms/smart-football-realm/.well-known/openid-configuration"
    )
    ok = False
    if code == 200:
        oidc = json.loads(body)
        ok = (
            oidc.get("issuer") == gateway_issuer
            and "authorization_endpoint" in oidc
            and "token_endpoint" in oidc
            and "jwks_uri" in oidc
        )
    record("Keycloak OIDC discovery matches gateway", ok, f"HTTP {code}")

    # 5. Supporting infrastructure (MinIO, RabbitMQ, Mailpit)
    code, _ = http_get("http://localhost:9000/minio/health/live")
    record("MinIO /minio/health/live", code == 200, f"HTTP {code}")

    code, _ = http_get("http://localhost:15672/")
    record("RabbitMQ console (15672)", code == 200, f"HTTP {code}")

    code, body = http_get("http://localhost:8025/api/v1/messages")
    record("Mailpit API (8025)", code == 200 and "messages" in body, f"HTTP {code}")

    # 6. AI Engine probes, Prometheus metrics & API validation
    code, body = http_get("http://localhost:8000/health")
    ok = code == 200 and "football-performance-ai" in body
    record("AI Engine /health", ok, f"HTTP {code}")

    code, body = http_get("http://localhost:8000/ready")
    ok = code == 200
    if ok:
        ready = json.loads(body)
        ok = (
            ready.get("status") == "ready"
            and ready.get("rabbitConnected") is True
            and ready.get("exchange") == "sfa.analysis.events"
            and ready.get("queue") == "sfa.analysis.requests"
        )
    record("AI Engine /ready (RabbitMQ connected)", ok, f"HTTP {code}")

    code, body = http_get("http://localhost:8000/metrics")
    record("AI Engine /metrics (Prometheus)", code == 200 and "http_requests" in body, f"HTTP {code}")

    code, body = http_post_json(
        "http://localhost:8000/v1/events/from-owners",
        {
            "fps": 25.0,
            "owners": ["T"] * 10 + [None] * 5 + ["A"] * 10,
            "target": "T",
            "team_of": {"T": 0, "A": 0},
        },
    )
    ok = code == 200 and "segments" in body and "performance" in body
    record("AI Engine /v1/events/from-owners (valid)", ok, f"HTTP {code}")

    code, body = http_post_json(
        "http://localhost:8000/v1/events/from-owners",
        {"fps": 25.0, "owners": [], "target": "T", "team_of": {"T": 0}},
    )
    record("AI Engine /v1/events/from-owners (empty)", code == 200, f"HTTP {code}")

    code, _ = http_post_json("http://localhost:8000/v1/events/from-owners", {"fps": "bad"})
    record("AI Engine /v1/events/from-owners (invalid 422)", code == 422, f"HTTP {code}")

    passed = sum(1 for _, ok, _ in CHECKS if ok)
    total = len(CHECKS)
    print(f"\nSmoke summary: {passed}/{total} checks passed")
    return 0 if passed == total else 1


if __name__ == "__main__":
    sys.exit(main())
