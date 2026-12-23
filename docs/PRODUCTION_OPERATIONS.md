# CareerPilot AI — Production Operations, SMTP & Backup Guide

## 1. Manual SMTP Configuration (Password Recovery)

Password reset tokens are stored strictly as SHA-256 hashes with a 15-minute expiration, single-use atomic consumption, and immediate JWT session invalidation (`users.token_version`).

Real email delivery is disabled by default (`MAIL_ENABLED=false`). To enable Gmail SMTP manually in your local `.env` or production environment (never commit real credentials):

1. Enable **2-Step Verification** on the sender Google account.
2. Generate a 16-character **Google App Password** for "Mail".
3. Configure these variables in `.env` (or your hosting platform's secret manager):
   ```dotenv
   MAIL_ENABLED=true
   MAIL_FROM_ADDRESS=your-sender@gmail.com
   MAIL_FROM_NAME=CareerPilot AI
   SPRING_MAIL_HOST=smtp.gmail.com
   SPRING_MAIL_PORT=587
   SPRING_MAIL_USERNAME=your-sender@gmail.com
   SPRING_MAIL_PASSWORD=your_16_char_app_password
   SPRING_MAIL_SMTP_AUTH=true
   SPRING_MAIL_STARTTLS_ENABLE=true
   FRONTEND_BASE_URL=http://localhost:5173   # Use https://your-domain.com in production
   ```
4. Restart the Spring Boot backend.
5. Verify `GET /api/auth/recovery-status` returns `"emailDeliveryConfigured": true`.
6. Test end-to-end with your own inbox before announcing email recovery in production.

For non-Gmail providers (e.g., Brevo, Mailgun, Amazon SES, Resend SMTP), supply that provider's SMTP host, port, username, and API/SMTP password.

---

## 2. Database Backup & Recovery

Always back up MySQL **before** applying schema migrations or deploying major updates:

### Backup (Windows PowerShell)
```powershell
$env:MYSQL_PWD = "<enter-password-without-committing>"
& "C:\Program Files\MySQL\MySQL Server 9.3\bin\mysqldump.exe" `
  -h localhost -P 3306 -u root `
  --single-transaction --routines --triggers `
  careerpilot_ai `
  --result-file="careerpilot_ai_backup_$(Get-Date -Format 'yyyyMMdd_HHmmss').sql"
Remove-Item Env:MYSQL_PWD
```

### Restore
```powershell
$env:MYSQL_PWD = "<enter-password-without-committing>"
Get-Content "careerpilot_ai_backup_YYYYMMDD_HHMMSS.sql" |
  & "C:\Program Files\MySQL\MySQL Server 9.3\bin\mysql.exe" -h localhost -P 3306 -u root careerpilot_ai
Remove-Item Env:MYSQL_PWD
```

### Operational Guidance
- `.gitignore` excludes `*.sql` backups and dumps while keeping `database/schema.sql` and `backend/src/main/resources/db/migration/*.sql`.
- Store production backups encrypted off-host with automated daily retention (e.g., 7 daily, 4 weekly) and periodically test restores into an isolated database.
- Flyway runs automatically on startup (`ddl-auto: validate`); never edit already-applied migrations (`V1`–`V7`).

---

## 3. Rate Limiting Architecture

`RateLimitService` + `RateLimitFilter` implement **single-instance, in-memory fixed-window rate limiting** returning HTTP `429 Too Many Requests` with `Retry-After` headers.

- **Single-instance scope**: Counters live in JVM memory (`ConcurrentHashMap`). Suitable for one backend instance.
- **Distributed upgrade path**: For horizontal scaling (multiple containers/replicas), replace `RateLimitService` with a shared backing store (e.g., **Redis + Bucket4j**) and/or enforce edge limits at your reverse proxy / API gateway (Nginx, Cloudflare, Kong).
- **`X-Forwarded-For`**: Leave `RATE_LIMIT_TRUST_PROXY_HEADERS=false` unless the backend sits strictly behind a trusted reverse proxy that strips/overwrites client-supplied forwarding headers.

---

## 4. Credential Hygiene & Rotation

During Phase 7, real-looking database and AI provider keys were discovered in `.env.example` (now sanitized to placeholders). Although `CareerPilot-AI/` is not tracked in any local Git commit history, rotate the MySQL password, Groq key, OpenRouter key, and Gemini key if `.env.example` was ever shared, synced to cloud drives, or copied outside your machine.
