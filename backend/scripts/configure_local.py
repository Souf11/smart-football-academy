"""Create ignored, local-only credentials without printing them or replacing an existing .env."""
import base64
import secrets
from pathlib import Path

backend = Path(__file__).resolve().parents[1]
destination = backend / ".env"
if destination.exists():
    raise SystemExit("backend/.env already exists; it has been preserved.")
lines = []
for line in (backend / ".env.example").read_text(encoding="utf-8").splitlines():
    if "=change-me-" in line:
        line = line.split("=", 1)[0] + "=" + secrets.token_urlsafe(32)
    if line.startswith("MEDICAL_ENCRYPTION_KEY="):
        line = "MEDICAL_ENCRYPTION_KEY=" + base64.b64encode(secrets.token_bytes(32)).decode("ascii")
    lines.append(line)
destination.write_text("\n".join(lines) + "\n", encoding="utf-8")
print("Created backend/.env with generated local credentials. Keep this ignored file private.")
