# CareerPath AI

<p align="center"><img src="docs/social-preview.png" alt="CareerPath AI: professions are changing, choose wisely" width="900"></p>

<p align="center">
  <a href="https://careerpath-ai-118e.onrender.com"><b>Live demo</b></a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#architecture">Architecture</a><br>
  <sub>The demo runs on a free tier and sleeps when idle: the first load can take up to a minute.</sub>
</p>

**Career guidance in Hebrew, English and Russian.** Which professions are fading, which stay solid and which are just emerging,
with an AI advisor grounded in a knowledge base (RAG on Gemini / Vertex AI), an interest quiz (Holland RIASEC) and a personal skills roadmap.

**Stack:** Java 21 · React 19 · hybrid RAG (BM25 + trigrams + RRF) · Vertex AI Gemini · esbuild · Docker · GitHub Actions

![Home](docs/home.png)

| AI advisor with cited sources | Interest quiz (RIASEC) |
|---|---|
| ![Advisor](docs/advisor.png) | ![Quiz](docs/quiz.png) |

| Profession page and roadmap (English) | The same page in Hebrew (RTL) |
|---|---|
| ![Profession](docs/profession.png) | ![Hebrew](docs/profession-he.png) |

![Catalog](docs/catalog.png)

## Why this exists

Technology, AI in particular, is reshaping the job market faster than people can follow. The information exists but is scattered.
CareerPath AI collects it in one place and explains it plainly, so that a decision about a career is made calmly and consciously.
The in-app "About" page is written for users; this README is for developers.

## Features

- **42 professions** in three categories (declining / stable / emerging), including 20 IT and mathematics careers (data science, ML and MLOps, quant, actuary, cryptography, quantum software and more), with search, filters and sorting. Search uses the same hybrid RAG index. Every profession has its own line icon drawn for the app, coloured by category.
- **Three languages: Hebrew, English, Russian**, with a full right-to-left layout for Hebrew. The language is detected from the browser, can be switched in the header and is sent to the API as `X-Lang`.
- **AI advisor.** Answers are built only from retrieved knowledge-base fragments; every claim carries a source number `[n]`.
- **Hallucination guard:** if a question is not covered by the knowledge base, the server answers with a refusal and does not call the model.
- **RIASEC quiz:** 12 statements, radar chart, ranked matching professions with an explanation.
- **Roadmap:** mark skills you already have, get readiness in % and an estimate based on hours per week.
- **Compare** 2-3 professions, **favourites** and quiz history (stored server-side, anonymous, no sign-up).
- Light and dark themes, responsive layout, keyboard accessible.

## Architecture

```
React SPA ──► Java 21 API (HttpServer + virtual threads)         X-Lang: ru | en | he
                 ├─ per language: KnowledgeBase → Analyzer → HybridIndex (BM25 + trigram TF-IDF → RRF + title boost)
                 ├─ AdvisorService: retrieve → coverage guard → generate → answer with sources
                 │     ├─ VertexGeminiGenerator  (Vertex AI REST, grounded prompt in the user's language)
                 │     └─ ExtractiveGenerator    (fallback: cited sentences from the sources)
                 ├─ QuizService / RoadmapService / CatalogService
                 └─ UserStore (JSON file, atomic writes)
```

- **No external Java dependencies:** own JSON parser, JDK HTTP server, Vertex AI client on `java.net.http`.
- **Works without an LLM:** extractive mode by default. If Vertex AI is configured but unavailable, the answer falls back automatically with a warning.
- **Multilingual retrieval:** one analyzer per language (Russian and English stemmers, Hebrew prefix/suffix stripping, niqqud and final-letter folding, per-language stop-words and aliases such as AI / ML / income).
- **Data model:** `professions.json` holds language-neutral numbers (risk, demand, RIASEC vector, roadmap weeks, skill indices); `text.{ru,en,he}.json` hold all words, quiz questions and advisor messages. A test checks that all three languages are structurally identical.
- **Security:** CSP without inline scripts, 64 KB body limit, 20 requests/min on `/api/advisor`, input validation, path-traversal protection, validated anonymous `X-Client-Id`, gzip for static assets.

## Quick start

Requires only **JDK 21**. The built frontend is already in `src/main/resources/static`.

```bash
./scripts/build.sh                  # builds build/careerpath.jar
java -jar build/careerpath.jar      # http://localhost:8080
./scripts/test.sh                   # 49 checks, no JUnit needed
```

### Frontend changes

Node.js 22+:

```bash
cd frontend
npm install
npm run build        # rebuilds ../src/main/resources/static
npm run dev          # watch mode; run the server with STATIC_DIR=src/main/resources/static
```

Add `?debug=1` to a hash route (e.g. `/#/advisor?debug=1`) to show developer details: generation mode, latency, retrieval scores.

### Docker

```bash
docker build -t careerpath-ai .
docker run -p 8080:8080 -v careerpath-data:/data careerpath-ai
```

## Enabling Gemini on Vertex AI

```bash
gcloud auth login
gcloud services enable aiplatform.googleapis.com --project YOUR_PROJECT

export GCP_PROJECT=YOUR_PROJECT
export GCP_LOCATION=us-central1        # optional
export GEMINI_MODEL=gemini-2.5-flash   # optional: any Gemini model available in your project
java -jar build/careerpath.jar
```

The token is taken from `VERTEX_ACCESS_TOKEN`, then the metadata server (Cloud Run / GCE), then `gcloud auth print-access-token`.

## Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `PORT` | `8080` | HTTP port |
| `DATA_DIR` | `data` | directory for favourites and quiz history |
| `GCP_PROJECT` | unset | enables Vertex AI |
| `GCP_LOCATION` | `us-central1` | Vertex AI region |
| `GEMINI_MODEL` | `gemini-2.5-flash` | model id |
| `ALLOWED_ORIGIN` | unset | CORS origin (only if the frontend is on another domain) |
| `TRUST_PROXY` | `false` | read client IP from `X-Forwarded-For` behind a reverse proxy |
| `STATIC_DIR` | unset | serve the frontend from a folder (development) |

## API

All content endpoints accept the language via the `X-Lang` header or `?lang=` (`ru`, `en`, `he`; default `en`).

| Method | Path | Description |
|---|---|---|
| GET | `/api/health` | status and generation mode |
| GET | `/api/professions?category=&q=&sort=` | catalog |
| GET | `/api/professions/{id}` | profession and related ones |
| POST | `/api/advisor` | `{question, history[]}` → answer, sources, retrieval scores |
| GET/POST | `/api/quiz/questions`, `/api/quiz/score` | RIASEC quiz |
| POST | `/api/roadmap` | `{professionId, skills[], hoursPerWeek}` |
| POST | `/api/compare` | `{ids:[2-3]}` |
| GET/PUT/DELETE | `/api/saved[/{id}]` | favourites (`X-Client-Id` header) |

## Tests

`scripts/test.sh` runs 49 checks: JSON, Russian/English/Hebrew analyzers, three-language data consistency, retrieval quality in every language (including typos and off-topic guards), the RIASEC quiz, roadmap, the Vertex AI client against a local mock server (request shape and fallback) and end-to-end HTTP tests (validation, limits, language selection, storage restart, security).

## Project structure

```
src/main/java/dev/careerpath/   i18n/ kb/ rag/ llm/ service/ store/ web/ util/
src/main/resources/data/        professions.json, text.ru.json, text.en.json, text.he.json
src/main/resources/static/      built React frontend
src/test/java/                  SelfTest.java
frontend/                       React sources (esbuild), i18n dictionaries in src/i18n/
scripts/                        build.sh, test.sh
```

## Limitations and roadmap

- Automation-risk, demand and income scores are **approximate** and reflect general trends, not official statistics.
- Hebrew and English texts were machine-assisted translations and deserve a review by native speakers.
- Retrieval is lexical (BM25 + n-grams). Next step: semantic embeddings (Vertex AI `text-embedding`) in the same hybrid fusion.
- Streaming answers (SSE) and a larger knowledge base.
- The Vertex AI client is tested against a mock server; run it once against a real project before relying on it.

## License

MIT
