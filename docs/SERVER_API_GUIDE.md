# VakEdit Server — REST API & Operations Guide

The standalone [`vakedit-server`](https://github.com/MrShashankBisht/vakedit-server) repository provides the optional stateless cloud-sync REST API built with **Kotlin 2.2 + Spring Boot 3.4.3** (Java 17), **PostgreSQL 16**, **Flyway**, **HS256 JWT Bearer authentication**, and **RFC 7807 `ProblemDetail`** error responses.

---

## 1. Environment Base URLs

| Environment | Branch | Origin / Runtime | Public HTTPS Base URL | Swagger UI |
| :--- | :--- | :--- | :--- | :--- |
| **Development** | `development` | VPS `127.0.0.1:8301` | `https://dev.vakedit.com` | `https://dev.vakedit.com/swagger-ui.html` |
| **Staging** | `staging` | VPS `127.0.0.1:8302` | `https://staging.vakedit.com` | `https://staging.vakedit.com/swagger-ui.html` |
| **Production** | `main` | AWS ECS Fargate + ALB (`ap-south-1`, behind CloudFront) | `https://vakedit.com` | `https://vakedit.com/swagger-ui.html` |

*(Shortcut `/docs` redirects to `/swagger-ui.html` in every environment, e.g., `https://vakedit.com/docs`, and legacy `https://shashankbisht.com/vakedit*` paths `301`/`308` redirect to `vakedit.com`.)*

---

## 2. Endpoints Reference

### Public Discovery, Health & OpenAPI
| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/` | Service metadata JSON (`service`, `status`, `environment`, `version`, `docs`, `health`) |
| `GET` | `/actuator/health` | Overall Spring Boot Actuator health status |
| `GET` | `/actuator/health/liveness` | Container liveness probe |
| `GET` | `/actuator/health/readiness` | Readiness probe (verifies PostgreSQL DB connection) |
| `GET` | `/actuator/info` | Application name, version, and environment metadata |
| `GET` | `/swagger-ui.html` | Interactive Swagger UI |
| `GET` | `/v3/api-docs` | OpenAPI 3 JSON specification (`X-Forwarded-Prefix` aware) |

### Authentication (`/api/v1/auth`) — Public
| Method | Path | Request Body | Behavior |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/oauth/{provider}` | `{"token":"...","isAuthorizationCode":false,"redirectUri":null}` | Supports `google` and `linkedin`. Verifies token/code against OIDC endpoints, upserts `users` + `user_auth_providers`, issues `{ accessToken, refreshToken, tokenType, expiresInSeconds, user }`. |
| `POST` | `/api/v1/auth/refresh` | `{"refreshToken":"..."}` | Validates non-revoked, non-expired refresh token (SHA-256 hashed in DB), revokes old token, and rotates a new `{ accessToken, refreshToken }`. |
| `POST` | `/api/v1/auth/logout` | `{"refreshToken":"..."}` | Revokes active refresh token (`204 No Content`). |

### User Profile (`/api/v1/users/me`) — Bearer JWT Required
| Method | Path | Request Body | Behavior |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/users/me` | — | Returns authenticated `UserProfileResponse` + `linkedProviders`. |
| `PATCH` | `/api/v1/users/me` | `{"displayName":"...","avatarUrl":"...","bio":"..."}` | Updates profile fields; trims values and rejects blank `displayName`. |
| `DELETE` | `/api/v1/users/me` | — | Permanently deletes user account and cascades `user_auth_providers`, `refresh_tokens`, and `projects` (`204 No Content`). |

### Projects (`/api/v1/projects`) — Bearer JWT Required
| Method | Path | Request / Query | Behavior |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/projects` | `?page=0&size=20&updatedAfter=<ISO-8601>` | Paginated list (`size` clamped `1..100`) of non-deleted projects owned by the caller, sorted by `updatedAt DESC`. |
| `GET` | `/api/v1/projects/{id}` | Path UUID | Returns project snapshot + `LOCAL` asset paths (`403` if non-owner, `404` if missing/soft-deleted). |
| `POST` | `/api/v1/projects` | `{"title":"...","projectJson":"{...}","clientUpdatedAt":"...","assets":[...]}` | Validates `projectJson` is a valid JSON object, persists `version = 0` and `LOCAL` asset references (`s3*` forced `null`), returns `201 Created`. |
| `PUT` | `/api/v1/projects/{id}` | `{"title":"...","projectJson":"{...}","expectedVersion":0,"clientUpdatedAt":"...","assets":[...]}` | Enforces ownership + optimistic locking (`409 Conflict` if `expectedVersion != version`), bumps `version`, replaces assets. |
| `DELETE` | `/api/v1/projects/{id}` | Path UUID | Soft-deletes project by setting `deleted_at` (`204 No Content`). |

### Custom Text Styles (`/api/v1/text-styles`) — Bearer JWT Required
| Method | Path | Request / Query | Behavior |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/text-styles` | `?updatedAfter=<ISO-8601>` | Lists non-deleted saved custom text styles owned by the caller, sorted by `updatedAt DESC`. |
| `POST` | `/api/v1/text-styles` | `{"id":"<optional-uuid>","name":"...","fontId":"oswald","fontSizeSp":30.0,"textColorArgb":4294967295,...}` | Creates or upserts (by optional client UUID) a saved text style (`201 Created`). |
| `PUT` | `/api/v1/text-styles/{id}` | Same body | Updates an existing owned text style (`403` if non-owner, `404` if missing/deleted). |
| `DELETE` | `/api/v1/text-styles/{id}` | Path UUID | Soft-deletes a text style (`204 No Content`). |

### Whisper Studio Auto-Captions (`/api/v1/transcriptions`) — Bearer JWT Required
| Method | Path | Request / Query | Behavior |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/transcriptions/audio` | `multipart/form-data` (`file`, optional `projectId`, `languageMode=auto`, `captionMode=MULTI_LAYER`, `stylePreset`, `textStyleId`, `headerText`) | Validates file (`100MB` Spring Boot / `128M` Nginx limit), creates `PENDING` job, returns `202 Accepted`, and asynchronously uploads + polls Whisper Studio (`/files/upload` → `/transcriptions` → `/segments/by-result/{id}`) to populate `engineTimelineJson` (`trackLane=0` sentences, `trackLane=1` words, `trackLane=2` top header). |
| `GET` | `/api/v1/transcriptions/{id}` | Path UUID | Polls job status (`PENDING`, `UPLOADING`, `QUEUED`, `PROCESSING`, `COMPLETED`, `FAILED`) and returns `engineTimelineJson` (`403` if non-owner). |
| `GET` | `/api/v1/transcriptions` | `?page=0&size=20` | Paginated list of transcription jobs owned by the caller. |

---

## 3. RFC 7807 `ProblemDetail` Error Responses

All error responses use `Content-Type: application/problem+json` with `status`, `title`, `detail`, and `instance`:

| HTTP Status | Title | Trigger |
| :--- | :--- | :--- |
| `400 Bad Request` | `Bad Request` / `Validation Failed` / `Malformed Request Body` / `Invalid Parameter` | Unsupported OAuth provider, invalid/non-object `projectJson`, DTO validation error, malformed JSON body, invalid UUID |
| `401 Unauthorized` | `Unauthorized` | Missing/expired/invalid JWT Bearer token, invalid OAuth2 token, revoked/expired refresh token |
| `403 Forbidden` | `Forbidden` | Accessing, updating, or deleting another user's project |
| `404 Not Found` | `Resource Not Found` | Deleted user, missing project, or soft-deleted project |
| `405 Method Not Allowed` | `Method Not Allowed` | Unsupported HTTP verb on route |
| `409 Conflict` | `Version Conflict` | Stale `expectedVersion` in `PUT /api/v1/projects/{id}` |
| `413 Payload Too Large` | `Payload Too Large` | Multipart audio upload exceeds `100MB` |
| `502 Bad Gateway` | `Transcription Upstream Error` | Whisper Studio API authentication or upstream error |

---

## 4. Quick Verification Commands

```bash
# Public health & metadata
curl -fsS https://vakedit.com/api/
curl -fsS https://vakedit.com/actuator/health/readiness

# Google OAuth2 login
curl -X POST https://vakedit.com/api/v1/auth/oauth/google \
  -H "Content-Type: application/json" \
  -d '{"token":"<GOOGLE_ID_OR_ACCESS_TOKEN>"}'

# Create project snapshot
curl -X POST https://vakedit.com/api/v1/projects \
  -H "Authorization: Bearer <ACCESS_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{"title":"Demo","projectJson":"{\"id\":\"p1\",\"clips\":[]}","assets":[{"assetType":"VIDEO","localStoragePath":"/Movies/demo.mp4"}]}'
```
