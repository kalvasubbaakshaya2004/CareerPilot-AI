# CareerPilot AI — Free Cloud Deployment Guide (Render + TiDB Cloud Starter)

> **Budget target: ₹0 / month.** No paid services are required. Do not commit secrets or real `.env` files to GitHub.

---

## 1. Deployment Architecture

```text
Browser (HTTPS)
   │
   ▼
Render Free Web Service (Docker, 512 MB RAM, Singapore recommended)
   ├── Serves React production bundle from classpath:/static/ (same-origin)
   ├── Forwards extensionless SPA routes (/app/*, /login, /reset-password) → index.html
   ├── Exposes REST API (/api/**) with HttpOnly JWT cookies, CSRF, CORS, Rate Limiting
   ├── Exposes /actuator/health (status only; details hidden; Swagger disabled in prod)
   │
   ├──► TiDB Cloud Starter (AWS Singapore, port 4000, TLS VERIFY_IDENTITY)
   │       └── Database: careerpilot_ai (Flyway V1–V7 + Hibernate validate)
   │
   ├──► Free-Tier AI Providers (Groq primary → OpenRouter → Gemini fallback)
   ├──► Permitted Public Job Boards (bounded timeouts, cache-first)
   └──► Password Recovery Email:
           • Render Free: Resend HTTPS API (MAIL_PROVIDER=resend, port 443)
           • Local / SMTP-capable hosts: Gmail SMTP (MAIL_PROVIDER=smtp, port 587)
```

Because React and Spring Boot run on the **exact same origin** (`https://<service>.onrender.com`), cookies (`careerpilot_access_token` + `XSRF-TOKEN`) work reliably with `SameSite=Lax; Secure` and no cross-site third-party cookie blocking.

---

## 2. Safe TiDB Cloud Compatibility Testing Procedure (Run Before First Production Cutover)

All 7 existing Flyway migrations (`V1`–`V7`) were reviewed statically and use standard MySQL 8 DDL/DML supported by TiDB Cloud Starter (`v6.6+` / `v7.5+` / `v8.5+`). **Never test against production user data.**

### Risk Items to Verify Live on TiDB Starter
1. **Self-referencing foreign key (`V5`)**: `fk_iq_parent` (`interview_questions.parent_question_id → interview_questions.id ON DELETE SET NULL`).
2. **Correlated scalar subquery `UPDATE` (`V5`)**: Backfill `UPDATE` statements on `interview_sessions` and `interview_questions` (touch 0 rows on an empty DB, but verify TiDB parser acceptance).
3. **Index rename sequence (`V2`)**: `ALTER TABLE skills DROP INDEX uk_skill_name;` followed by `ADD UNIQUE KEY uk_skill_user_name (user_id, name);`.
4. **TLS `VERIFY_IDENTITY` truststore**: Confirm `eclipse-temurin:21-jre-jammy` trusts the cluster's root CA (TiDB Cloud Starter uses ISRG Root X1 / standard public CAs).
5. **Hibernate `ddl-auto: validate`**: Confirm `TINYINT(1)` / `BOOLEAN`, `DECIMAL(4,1)`, `DATETIME(6)`, `LONGTEXT`, and `BIGINT` match all JPA entities.

### Step-by-Step Verification (Zero Risk to Local MySQL)
1. In TiDB Cloud Console, confirm `careerpilot_ai` exists on your Starter cluster (AWS Singapore). Optionally create a temporary throwaway schema (e.g., `careerpilot_compat_test`) first if you want zero impact on `careerpilot_ai`.
2. Ensure your TiDB SQL user has `SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, DROP` on that database (omit `createDatabaseIfNotExist=true` in `DB_URL`).
3. Confirm TLS connection manually from your machine (optional, never paste passwords into chat):
   ```powershell
   & "C:\Program Files\MySQL\MySQL Server 9.3\bin\mysql.exe" `
     --ssl-mode=VERIFY_IDENTITY `
     -h <tidb-host> -P 4000 -u <tidb-user> -p careerpilot_ai `
     -e "SELECT VERSION(); SHOW VARIABLES LIKE 'foreign_key_checks';"
   ```
   Confirm `foreign_key_checks` is `ON`.
4. Run a one-time Flyway + Hibernate validation startup against TiDB (either locally using temporary env vars in your terminal session — **never overwriting `.env`** — or during first Render deploy into an empty `careerpilot_ai` database).
5. Verify all 7 migrations succeeded:
   ```sql
   SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
   SHOW TABLES;
   ```
6. Note on **TiDB `AUTO_INCREMENT`**: TiDB assigns IDs non-contiguously across distributed nodes (`AUTO_ID_CACHE`). CareerPilot AI never assumes contiguous IDs, so this is completely safe.
7. Note on **local MySQL data migration**: If you later want to copy local `a@gmail.com` data into TiDB, do so carefully via a sanitized dump **after** confirming V1–V7 pass cleanly — never drop or overwrite local MySQL.

---

## 3. Render Dashboard Deployment Steps

1. **Create Web Service**:
   - In Render Dashboard → **New +** → **Web Service**.
   - Connect your GitHub repository: `kalvasubbaakshaya2004/CareerPilot-AI`.
   - **Branch**: `main` (after you review and push Phase 9A).
   - **Region**: **Singapore** (lowest latency to TiDB Cloud Starter AWS Singapore).
   - **Runtime**: **Docker**.
   - **Root Directory**: leave blank (`.` — project root).
   - **Dockerfile Path**: `./Dockerfile`.
   - **Docker Build Context Directory**: `.`.
   - **Instance Type**: **Free** (512 MB RAM, 0.1 CPU — ₹0/month).
   - **Health Check Path**: `/actuator/health`.
2. **Add Environment Variables** (Render → **Environment**):
   - Copy every variable from [`.env.production.example`](../.env.production.example) and supply real values **only inside Render Dashboard**.
   - Mandatory minimum set to pass `ProductionConfigValidator` startup checks:
     - `SPRING_PROFILES_ACTIVE=prod`
     - `FRONTEND_BASE_URL=https://<your-service>.onrender.com` (no trailing slash)
     - `CORS_ALLOWED_ORIGINS=https://<your-service>.onrender.com`
     - `DB_URL=jdbc:mysql://<tidb-host>:4000/careerpilot_ai?sslMode=VERIFY_IDENTITY&enabledTLSProtocols=TLSv1.2,TLSv1.3&serverTimezone=UTC`
     - `DB_USERNAME=<tidb-user>`
     - `DB_PASSWORD=<tidb-password>`
     - `JWT_SECRET=<64-char random hex secret>` (generate via `openssl rand -hex 32` or PowerShell RNG — never reuse placeholders)
     - `JWT_COOKIE_SECURE=true`
     - `SECURITY_HSTS_ENABLED=true`
     - `GROQ_API_KEY`, `OPENROUTER_API_KEY`, `GEMINI_API_KEY` (at least one provider key)
   - Do **not** set `VITE_API_BASE_URL` (Dockerfile builds with `VITE_API_BASE_URL=""` for same-origin requests).
3. **Click Deploy Web Service** and watch the build & startup logs:
   - Expect ~3–6 minutes on first cold Docker build (subsequent builds reuse cached Maven/npm layers).
   - Look for: `Successfully validated 7 migrations` (or `Current version ... 7`), `Tomcat started on port 10000`, and `Started CareerPilotApplication`.
4. **Post-Deploy Smoke Test**:
   - `GET https://<service>.onrender.com/actuator/health` → `200 {"status":"UP"}`
   - `GET https://<service>.onrender.com/api/auth/recovery-status` → `200` (verify strict API CSP `default-src 'none'`)
   - Open `https://<service>.onrender.com/` → verify warm UI loads with zero console/CSP errors and favicon renders.
   - Deep-link refresh test: navigate to `/login` and `/app/dashboard` and press browser Reload (`F5`) → must return SPA HTML (`200`), never `404`.
   - `GET https://<service>.onrender.com/swagger-ui.html` → disabled in `prod`.
   - `GET https://<service>.onrender.com/assets/nonexistent.js` → real `404` JSON, not `index.html`.
   - Register a temporary test account, test login, dashboard, resume upload, job finder (cached first), logout, then remove the temp account.

---

## 4. Email Delivery on Render Free (SMTP Blocked → HTTPS Alternative)

**Important**: Render Free Web Services block outbound SMTP ports **25, 465, and 587**. Your local Gmail SMTP integration (`SmtpEmailService`, `MAIL_PROVIDER=smtp`) is fully preserved for local development.

For password reset emails on Render Free:
1. Create a free account on **Resend** (free tier: 3,000 emails/month, 100/day, HTTPS port 443).
2. Verify your sender email/domain and generate an API key.
3. Set in Render Environment:
   - `MAIL_ENABLED=true`
   - `MAIL_PROVIDER=resend`
   - `MAIL_FROM_ADDRESS=<verified-sender-email>`
   - `MAIL_FROM_NAME=CareerPilot AI`
   - `RESEND_API_KEY=<your-resend-key>`
   - `MAIL_HEALTH_ENABLED=false`
4. Redeploy / restart, verify `GET /api/auth/recovery-status` returns `"emailDeliveryConfigured": true`, and test against your own inbox.

---

## 5. Free-Tier Limitations & Resource Profile

| Limit | Impact | Mitigation Built In |
| :--- | :--- | :--- |
| **Render Free spin-down** (15 min idle) | First request after sleep takes ~30–60s | `/actuator/health` ready; TiDB Hikari `connection-timeout=20s` |
| **512 MB container RAM** | OOM risk if heap unbounded or concurrency spikes | `MaxRAMPercentage=60.0` (~307 MB heap), `UseSerialGC`, `-Xss512k`, `Tomcat max=25 threads`, `Hikari max=5`, `JobFinder concurrency=4/2`, `greenhouse-include-content=false` |
| **750 free instance hrs/month** | Single always-eligible free service fits | React + Spring Boot combined in **1** Web Service |
| **No outbound SMTP on Free** | Gmail SMTP times out | `MAIL_PROVIDER=resend` (HTTPS port 443) added alongside SMTP |
| **Single-instance in-memory rate limits** | Counters reset on restart/redeploy | Acceptable for 1 free instance; upgrade to Redis + Bucket4j if scaling |
| **Ephemeral container disk** | No local file persistence | Resumes parsed in-memory and stored as text in TiDB |
| **TiDB Starter free quota** | Idle disconnects / monthly RU limits | `keepalive-time=60s`, `max-lifetime=300s`, longer Job Finder cache TTL (`360 min`) |

---

## 6. Troubleshooting

| Symptom | Likely Cause | Resolution |
| :--- | :--- | :--- |
| Startup fails with `Invalid production configuration:` | Missing/placeholder secret, `JWT_COOKIE_SECURE=false`, wildcard CORS, or `http://` origin | Fix the exact variable name listed in the startup error (values are never logged) |
| `SSLHandshakeException` / cert verify error with TiDB | Wrong host, missing `sslMode=VERIFY_IDENTITY`, or custom CA needed | Copy exact host/port `4000` from TiDB Connect modal; confirm `enabledTLSProtocols=TLSv1.2,TLSv1.3` |
| `Communications link failure` after idle | TiDB idle connection closed | Lower `DB_MAX_LIFETIME_MS=240000` and keep `keepalive-time=60000` |
| Flyway error on `V5` or `V2` | Unsupported MySQL-specific syntax on older TiDB version | Confirm TiDB Cloud Starter version is `>=6.6` (usually `v7.5`/`v8.5`); inspect `flyway_schema_history` |
| Render restarts with **OOM (exit code 137)** | Peak memory exceeded 512 MB (e.g. large Job Finder refresh + PDF parsing) | Lower `JAVA_TOOL_OPTIONS` `MaxRAMPercentage=52.0`, `JOBFINDER_MAX_CONCURRENCY=2`, `JOBFINDER_BOARD_CONCURRENCY=1` |
| Blank page / blocked JS or fonts | Wrong CSP or `VITE_API_BASE_URL` baked to `localhost` | Ensure `VITE_API_BASE_URL=""` during Docker build and SPA route CSP allows `'self'` + Google Fonts |
| `403 Forbidden` on POST/PUT/DELETE | Missing/stale `XSRF-TOKEN` or `CORS_ALLOWED_ORIGINS` mismatch | Verify `FRONTEND_BASE_URL` and `CORS_ALLOWED_ORIGINS` exactly match `https://<service>.onrender.com` (no trailing slash) |
| Login succeeds, then next request returns `401` | Accessing over `http://` while `JWT_COOKIE_SECURE=true` | Always access via `https://<service>.onrender.com`; verify `forward-headers-strategy: framework` |
| Password reset emails never arrive | SMTP blocked on Render Free or `MAIL_ENABLED=false` | Switch to `MAIL_PROVIDER=resend` over HTTPS port 443 and verify sender address |

---

## 7. Rollback Procedure

1. **Application rollback on Render**: Go to Render → **Events / Deploys** → choose the previous healthy deploy → click **Rollback to this deploy** (restores prior immutable Docker image in ~1–2 minutes).
2. **Database rollback**: Flyway migrations `V1`–`V7` are strictly additive (`V7` only adds `users.token_version` and creates `password_reset_tokens`). Never edit applied migrations. For local/backup restoration, follow [`docs/PRODUCTION_OPERATIONS.md`](PRODUCTION_OPERATIONS.md).
3. **Emergency kill switch**: Set `MAIL_ENABLED=false` or lower `RATE_LIMIT_*` / `JOBFINDER_MAX_CONCURRENCY=1` in Render Environment and redeploy without touching code.
