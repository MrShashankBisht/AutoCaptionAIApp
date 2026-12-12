---
description: Phase 8 - Build Kotlin Spring Boot (Gradle) backend with Google/LinkedIn OAuth2, User Profile, and JSON Project CRUD
---

# PHASE 8: KOTLIN SPRING BOOT BACKEND (`:server`)

Read `ARCHITECTURE_CONTRACT.md` and `PROJECT_STATE.md` first, produce an Implementation Plan Artifact, and execute Phase 8.

## EXECUTION STEPS

### 1. Gradle Module & Infrastructure Setup
- Add `:server` to `settings.gradle.kts` using Kotlin 2.1+, Spring Boot 3.4+, Gradle Kotlin DSL, Spring Web, Spring Security, OAuth2 Client/Resource Server, Spring Data JPA, PostgreSQL driver, Flyway, Kotlinx Serialization / Jackson Kotlin, and SpringDoc OpenAPI.
- Add `docker-compose.yml` in `server/` spinning up PostgreSQL 16 for local development.
- Configure `application.yml` with environment-variable placeholders (`GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `LINKEDIN_CLIENT_ID`, `LINKEDIN_CLIENT_SECRET`, `JWT_SECRET`, `DB_URL`, `DB_USER`, `DB_PASSWORD`).

### 2. Database Schema (Flyway Migrations `V1__init.sql`)
Create normalized, indexed PostgreSQL tables:
- `users`: `id` (UUID PK), `email` (unique), `display_name`, `avatar_url`, `bio`, `created_at`, `updated_at`.
- `user_auth_providers`: `id` (UUID PK), `user_id` (FK), `provider` (`GOOGLE` | `LINKEDIN`), `provider_user_id`, unique constraint on `(provider, provider_user_id)`.
- `refresh_tokens`: `id` (UUID PK), `user_id` (FK), `token_hash`, `expires_at`, `revoked`.
- `projects`: `id` (UUID PK), `user_id` (FK), `title`, `project_json` (`JSONB` storing the serialized `VideoProject`), `version` (`BIGINT` for optimistic locking), `client_updated_at`, `created_at`, `updated_at`, `deleted_at` (nullable for soft delete).
- `project_assets`: `id` (UUID PK), `project_id` (FK), `asset_type` (`VIDEO` | `AUDIO` | `IMAGE`), `local_storage_path` (active), `storage_provider` (default `'LOCAL'`), `s3_bucket` (nullable, unused), `s3_object_key` (nullable, unused), `s3_region` (nullable, unused), `created_at`.

### 3. Security & OAuth2 Authentication (Google & LinkedIn Only)
- Implement stateless Spring Security filter chain with JWT Bearer authentication.
- Implement `OAuth2AuthService` supporting **Google** and **LinkedIn** login only, upserting `users` and `user_auth_providers`, and issuing `{ accessToken, refreshToken }`.
- Expose:
    - `POST /api/v1/auth/oauth/{provider}` (`google`, `linkedin`)
    - `POST /api/v1/auth/refresh`
    - `POST /api/v1/auth/logout` (revokes refresh token)

### 4. User Profile & Project CRUD Controllers (Strict Clean Architecture)
Follow Controller -> Service -> Repository separation with dedicated Request/Response DTOs (never expose JPA entities directly):
- **User Profile (`/api/v1/users/me`):**
    - `GET` current user profile + linked auth providers.
    - `PATCH` update `displayName`, `avatarUrl`, `bio`.
    - `DELETE` account and cascade cleanup.
- **Projects (`/api/v1/projects`):**
    - `GET /api/v1/projects` (paginated, excludes soft-deleted, supports optional `updatedAfter` timestamp for delta sync).
    - `GET /api/v1/projects/{id}` (enforces ownership check: only owner can read).
    - `POST /api/v1/projects` (saves `projectJson` + `localStoragePath` asset references; leaves S3 fields `null`).
    - `PUT /api/v1/projects/{id}` (enforces ownership + optimistic locking `version` check, returning `409 Conflict` on stale writes).
    - `DELETE /api/v1/projects/{id}` (soft delete setting `deleted_at`).
- **Global Error Handling:** Add `@RestControllerAdvice` returning RFC 7807 `ProblemDetail` JSON.
- **Observability:** Enable `/actuator/health` and Swagger UI at `/swagger-ui.html`.

### 5. Testing & Verification Gate
- Write unit tests for `ProjectService` (ownership enforcement, optimistic lock conflict, soft delete) and `UserProfileService`.
- Write MockMvc controller tests verifying `401 Unauthorized` on protected routes and valid CRUD flows.
- Run `./gradlew :server:test :server:bootJar` and ensure exit code `0`.
- Update `ARCHITECTURE_CONTRACT.md` and `PROJECT_STATE.md` with Phase 8 endpoints and completion status.