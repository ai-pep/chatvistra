# Chatvistra

A ChatGPT-style chat app: Angular 21 frontend, Spring Boot 4 / Java 21 backend, Spring AI with OpenAI, PostgreSQL storage.

Features: streamed answers (Server-Sent Events) with a Stop button, saved conversations with history, rename/delete, model picker, regenerate, Markdown with code highlighting and copy buttons, light/dark mode.

## Requirements

- Java 21
- Node 22 (Angular CLI 21)
- Docker (for PostgreSQL)
- An OpenAI API key

## Run locally

```bash
# 1. Database
docker compose up -d postgres

# 2. Backend (http://localhost:8080)
cd backend
export OPENAI_API_KEY=sk-...
./mvnw spring-boot:run

# 3. Frontend (http://localhost:4200, proxies /api to the backend)
cd frontend
npm install
npm start
```

## Run everything with Docker

```bash
cp .env.example .env   # then set OPENAI_API_KEY
docker compose --profile app up --build
```

Open http://localhost:8081.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `OPENAI_API_KEY` | none | OpenAI key (required for real answers) |
| `OPENAI_MODEL` | `gpt-4o-mini` | Spring AI default model |
| `OPENAI_MODELS` | `gpt-4o-mini,gpt-4.1-mini,gpt-4o` | Models shown in the picker; the first is the default |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | local `chatvistra` database | PostgreSQL connection |
| `CORS_ORIGINS` | `http://localhost:4200` | Allowed browser origins |
| `ALLOWED_EMAILS` | empty (anyone can sign up) | Comma-separated emails allowed to register |
| `SESSION_COOKIE_SECURE` | `false` | Set to `true` when served over HTTPS |

## API

| Method | Path | Description |
|---|---|---|
| POST | `/api/auth/register` | Create an account (JSON `email`, `password`) |
| POST | `/api/auth/login` / `/api/auth/logout` | Sign in (form `email`, `password`) / sign out |
| GET | `/api/auth/me` | Signed-in user, or 401 |
| GET | `/api/models` | Available models |
| GET / POST | `/api/conversations` | List / create conversations |
| PATCH / DELETE | `/api/conversations/{id}` | Rename or change model / delete |
| GET | `/api/conversations/{id}/messages` | Message history |
| POST | `/api/conversations/{id}/messages` | Send a message; streams `token`, `done`, `title` or `error` events |
| POST | `/api/conversations/{id}/regenerate` | Replace the last answer; same stream |

## Tests

```bash
cd backend && ./mvnw verify        # uses H2 and a mocked model
cd frontend && npm test -- --watch=false
```

## Deploy (Vercel + Render + Neon)

Vercel serves the Angular app on your domain and forwards `/api/*` to the Spring Boot backend on Render, so the browser sees a single site and the login cookie stays first-party. The database is on Neon, because free Render databases expire after 30 days.

1. **Database (Neon).** Create a project at [neon.com](https://neon.com), click **Connect**, and note the host, database, user and password. The backend needs:
   - `DB_URL` = `jdbc:postgresql://<host>/<database>?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory` (checks Neon's certificate against Java's trusted CAs and the hostname)
   - `DB_USERNAME`, `DB_PASSWORD`
2. **Backend (Render).** In the Render dashboard choose **New > Blueprint** and pick this repo. [`render.yaml`](render.yaml) creates the `chatvistra-api` service. Fill in `OPENAI_API_KEY`, the three `DB_*` values and `ALLOWED_EMAILS` (your email, to stop strangers signing up; leave empty to allow anyone). After deploying, `https://<service>.onrender.com/api/health` should return `{"status":"UP"}`. Tables are created on first start.
3. **Frontend (Vercel).** If Render gave the service a URL other than `https://chatvistra-api.onrender.com`, change the `/api` destination in [`frontend/vercel.json`](frontend/vercel.json) and push. Then in Vercel choose **Add New > Project**, import this repo, set **Root Directory** to `frontend` and deploy.
4. **Domain.** In the Vercel project open **Settings > Domains** and add a subdomain such as `chat.example.com`. If the domain already uses Vercel DNS, it works straight away; otherwise add the record Vercel shows (a `CNAME` to Vercel) at your DNS provider.

On Render's free plan the backend sleeps after 15 minutes without traffic, so the first request after that takes about a minute. The `starter` plan stays awake.

## Accounts

Everything except register and login needs a signed-in session, and each user sees only their own chats. Sessions are stored in PostgreSQL and last 14 days. POST requests need the `XSRF-TOKEN` cookie value echoed in an `X-XSRF-TOKEN` header; the Angular app does this automatically.

Chats saved before login existed are given to the first account that registers.
