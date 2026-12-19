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

## Accounts

Everything except register and login needs a signed-in session, and each user sees only their own chats. Sessions are stored in PostgreSQL and last 14 days. POST requests need the `XSRF-TOKEN` cookie value echoed in an `X-XSRF-TOKEN` header; the Angular app does this automatically.

Chats saved before login existed are given to the first account that registers.
