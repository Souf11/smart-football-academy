"""Boot the seven packaged domain services against configured PostgreSQL databases.

Use only with the intended local verification databases. No application data is seeded.
Services are stopped after migration/schema validation and liveness checks.
"""
import argparse
import json
import os
import re
import subprocess
import tempfile
import time
import urllib.request
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("--env-file", type=Path, required=True)
parser.add_argument("--postgres-port", default="5432")
args = parser.parse_args()
root = Path(__file__).resolve().parents[1]
settings = {}
for line in args.env_file.read_text(encoding="utf-8").splitlines():
    if line and not line.startswith("#") and "=" in line:
        key, value = line.split("=", 1)
        settings[key] = value

java = Path(os.environ["JAVA_HOME"]) / "bin" / ("java.exe" if os.name == "nt" else "java")
services = [("academy-service", "academy", "academy_db"), ("training-match-service", "training", "training_match_db"),
            ("video-service", "video", "video_db"), ("analytics-service", "analytics", "analytics_db"),
            ("notification-service", "notification", "notification_db"), ("medical-service", "medical", "medical_db"),
            ("payment-service", "payment", "payment_db")]
checks = []
for service, key, database in services:
    jar = root / "services" / service / "target" / f"{service}-1.0.0-SNAPSHOT.jar"
    if not jar.exists():
        raise SystemExit(f"Missing package for {service}; run mvnw verify first.")
    environment = {**os.environ, **settings,
                   "DB_URL": f"jdbc:postgresql://localhost:{args.postgres_port}/{database}",
                   "DB_USERNAME": "sfa_" + key, "DB_PASSWORD": settings[key.upper() + "_DB_PASSWORD"], "SERVER_PORT": "0"}
    arguments = [str(java), "-Xmx384m", "-jar", str(jar), "--sfa.messaging.dispatch-enabled=false",
                 "--spring.rabbitmq.listener.simple.auto-startup=false", "--spring.rabbitmq.dynamic=false",
                 "--sfa.analysis.dispatch-enabled=false", "--sfa.analysis.result-listener-enabled=false",
                 "--sfa.storage.retention-enabled=false", "--sfa.notifications.delivery.enabled=false",
                 "--sfa.notifications.events.enabled=false", "--sfa.payment.reminders-enabled=false",
                 "--logging.level.root=INFO", "--management.health.mail.enabled=false"]
    log = Path(tempfile.gettempdir()) / ("sfa-postgres-smoke-" + service + ".log")
    with log.open("w", encoding="utf-8") as output:
        process = subprocess.Popen(arguments, env=environment, stdout=output, stderr=subprocess.STDOUT,
                                   creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0)
        try:
            deadline = time.monotonic() + 150
            while time.monotonic() < deadline:
                text = log.read_text(encoding="utf-8", errors="replace")
                if process.poll() is not None:
                    raise RuntimeError(f"{service} exited before startup; inspect {log}.")
                match = re.search(r"Tomcat started on port (\d+)", text)
                if match and "Started " in text:
                    try:
                        with urllib.request.urlopen(f"http://localhost:{match.group(1)}/actuator/health/liveness", timeout=3) as response:
                            if response.status == 200:
                                checks.append({"service": service, "postgresMigrationsAndSchema": "passed", "liveness": "UP"})
                                print(json.dumps(checks[-1]), flush=True)
                                break
                    except OSError:
                        pass
                time.sleep(1)
            else:
                raise RuntimeError(f"{service} did not become live; inspect {log}.")
        finally:
            process.terminate()
            try:
                process.wait(timeout=15)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
report = Path(tempfile.gettempdir()) / "sfa-postgres-smoke-results.json"
report.write_text(json.dumps(checks, indent=2), encoding="utf-8")
