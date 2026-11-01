# Smart Football Academy

Backend foundation for the seven business domains in the project PDF, deployed as
**eight business services plus an API gateway (nine Java applications)**. A separate
player-service is retained for compatibility with the existing repository split.

Includes secured academy/team/player profiles, scheduling, video metadata, manual metrics,
inbox notifications, basic medical records and manual MAD payment records, with Keycloak
login/assignments and PostgreSQL migrations. Frontend/mobile application code and AI are separate work.

See [backend setup, service ports, API access and remaining scope](backend/README.md).
The backend Compose stack is separate from the existing [DevOps scaffold](devops/).
