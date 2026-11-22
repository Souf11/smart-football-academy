# Smart Football Academy

The Angular web app and Ionic mobile app use the same Spring API gateway and Keycloak realm. Use Docker Compose to run the complete browser setup.

## Start locally

From the repository root, run the configuration command the first time you set up the project. Keep the generated `backend/.env` private.

```powershell
python backend/scripts/configure_local.py
docker compose --env-file backend/.env -f backend/compose.yaml up --build -d
```

| App | Default address |
| --- | --- |
| Web | http://localhost:4200 |
| Ionic in the browser | http://localhost:8100 |
| API gateway | http://localhost:8080 |
| Keycloak admin console | http://localhost:8081/admin |
| Local email inbox | http://localhost:8025 |

Existing `.env` files can override the gateway and Keycloak ports. Use `KEYCLOAK_PUBLIC_URL` or the Compose port shown by `docker compose --env-file backend/.env -f backend/compose.yaml port keycloak 8080` to find the local console.

1. Sign in to the Keycloak admin console as `admin` using `KEYCLOAK_ADMIN_PASSWORD` from `.env`. In `smart-football-realm`, create a verified user with a password, give the user the `ADMIN` realm role, and set the protected `academy_id` attribute to a new UUID. In PowerShell, generate a UUID with `[guid]::NewGuid()`.
2. Open the web app at `localhost:4200`, sign in with the new account and complete the authenticator setup when prompted. Create your first branch and team under **Équipes**, then add players under **Joueurs**.
3. Use **Invitations** to onboard staff and families with the appropriate role and team or player assignments. Recipients sign in with the invited email address and sign in again after accepting the invitation to load their new scope.

For hot reload, stop the corresponding Compose client and run `npm ci` and `npm start` from `frontend/` or `mobile/`. Set `SFA_API_PROXY_TARGET` to the gateway URL when using a custom port. Docker Compose serves API paths through the client origins and initializes the private video and document buckets automatically.

See the [backend runbook](backend/README.md) for providers, identity configuration and service APIs. Video upload, playback and job status use the live API. Analysis results require a worker that consumes the RabbitMQ job contract. Card settlement and external messaging require configured provider accounts.
