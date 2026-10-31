"""Create local development credentials without printing or overwriting them."""
from pathlib import Path
import secrets

destination = Path(__file__).resolve().parents[1] / ".env"
if destination.exists():
    print("Existing backend/.env preserved.")
else:
    keys = [
        "POSTGRES_PASSWORD", "ACADEMY_DB_PASSWORD", "PLAYER_DB_PASSWORD",
        "TRAINING_DB_PASSWORD", "VIDEO_DB_PASSWORD", "ANALYTICS_DB_PASSWORD",
        "NOTIFICATION_DB_PASSWORD", "KEYCLOAK_ADMIN_PASSWORD",
    ]
    contents = "# Local development only; ignored by Git.\nKEYCLOAK_ADMIN=local-admin\n"
    contents += "".join(f"{key}={secrets.token_urlsafe(24)}\n" for key in keys)
    with destination.open("x", encoding="utf-8", newline="\n") as stream:
        stream.write(contents)
    print("Created backend/.env with random local development credentials.")
