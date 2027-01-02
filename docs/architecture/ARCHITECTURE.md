# Smart Football Academy - Architecture Overview

## 1. System Vision
Smart Football Academy is a university-grade football academy management platform coupled with an AI-powered computer vision engine for video match and drill analysis.

## 2. Monorepo Organization

```
smart-football-academy/
├── .github/workflows/          # CI/CD Workflows (GitHub Actions & GHCR)
├── backend/                    # Java 21 / Spring Boot 4.x Microservices
│   ├── common-library/         # Shared DTOs, Security & Messaging Schemas
│   └── services/               # 9 Maven applications (8 deployed services + API gateway)
│       ├── api-gateway/        # Spring Cloud Gateway & Keycloak OAuth2
│       ├── academy-service/    # Branches, Facilities, Coaches, Teams & Players (embeds player-service library)
│       ├── player-service/     # Optional standalone player library JAR
│       ├── training-match-service/ # Fixtures, Drills & Attendance
│       ├── video-service/      # Video Media Storage & Job Dispatcher
│       ├── analytics-service/  # AI Tracking Ingestion & Tactical KPIs
│       ├── notification-service/   # Push Notifications & Email Reminders
│       ├── medical-service/    # Encrypted Clinical Records & Consent
│       └── payment-service/    # Billing & Payment Webhooks
├── ai-engine/                  # Python 3.11, FastAPI, PyTorch, YOLO & MLOps
├── frontend/                   # Angular 18 Web Management Portal
├── mobile/                     # Ionic + Capacitor Mobile App
├── devops/                     # Infrastructure as Code, Containers, Orchestration
│   ├── docker/                 # Local docker-compose (Keycloak, Postgres, Redis, RabbitMQ, MinIO)
│   ├── terraform/              # IaC Environments (Dev / Prod)
│   ├── helm/                   # Kubernetes Umbrella Helm Chart
│   ├── argocd/                 # GitOps Declarations (App-of-Apps)
│   ├── monitoring/             # Prometheus, Grafana & OpenTelemetry Collector
│   └── sonarqube/              # Code Quality & Static Analysis Configs
└── docs/                       # Runbooks & Architecture Documentation
```

## 3. Technology Matrix

* **Backend**: Java 21, Spring Boot 4.2.1, Spring Cloud 2026.0.1 Gateway, Flyway, Micrometer.
* **Security**: Keycloak 24.0.5 (OIDC/OAuth2, JWT claims validation).
* **AI & Computer Vision**: Python 3.11, FastAPI, PyTorch, YOLO (Object Detection & Pose Estimation).
* **Data Storage**: PostgreSQL 16 (Relational DBs per service), Redis 7 (Caching & Sessions).
* **Event Broker**: RabbitMQ 3.13 (Asynchronous analysis queues & domain events).
* **Object Store**: MinIO / S3 (Video storage & DVC artifacts).
* **Web Frontend**: Angular 18, Tailwind/Bootstrap, Chart.js.
* **Mobile Frontend**: Ionic 8 + Capacitor 6 (Cross-platform iOS/Android).
* **Orchestration**: Kubernetes, Helm, Argo CD (GitOps).
* **Observability**: Prometheus, Grafana, OpenTelemetry Collector, Jaeger.
* **MLOps**: MLflow & DVC.

