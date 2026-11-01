"""Add missing local development credentials without rotating existing secrets."""
from pathlib import Path
import secrets

destination = Path(__file__).resolve().parents[1] / ".env"
keys = [
    "POSTGRES_PASSWORD", "ACADEMY_DB_PASSWORD", "PLAYER_DB_PASSWORD",
    "TRAINING_DB_PASSWORD", "VIDEO_DB_PASSWORD", "ANALYTICS_DB_PASSWORD",
    "NOTIFICATION_DB_PASSWORD", "MEDICAL_DB_PASSWORD", "PAYMENT_DB_PASSWORD",
    "KEYCLOAK_ADMIN_PASSWORD", "IDENTITY_ADMIN_CLIENT_SECRET",
]
previous = destination.read_text(encoding="utf-8") if destination.exists() else ""
existing = {line.split("=", 1)[0].strip() for line in previous.splitlines()
            if "=" in line and not line.lstrip().startswith("#")}
added = {key: secrets.token_urlsafe(24) for key in keys if key not in existing}
if "KEYCLOAK_ADMIN" not in existing:
    added["KEYCLOAK_ADMIN"] = "local-admin"
if added:
    with destination.open("a", encoding="utf-8", newline="\n") as stream:
        if previous and not previous.endswith("\n"):
            stream.write("\n")
        stream.write("".join(f"{key}={value}\n" for key, value in added.items()))
print(f"Local environment ready; {len(added)} missing values added, existing values preserved.")
