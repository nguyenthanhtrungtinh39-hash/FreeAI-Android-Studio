# PYZ Architecture v2 — ChatGPT + Codex + Agent + Model Development

## Product target

PYZ is a multi-surface AI workspace: conversational assistant, coding workspace, tool-using agents, and a controlled model-development laboratory. The Android app is the client and project cockpit; inference and heavy jobs belong on replaceable compute backends.

This is a target architecture, not a claim that every capability is already implemented.

## System map

```text
Android Client
  Chat UI / conversation store / attachments / project workspace
  Model & runtime settings / approval UI / run history
        |
        | HTTPS, versioned API, streaming events
        v
PYZ Gateway
  Authentication / quotas / request validation / audit metadata
        |
        v
PYZ Intelligence Core
  Conversation context + memory retrieval
  Planner -> specialist task graph -> reviewer
  Tool registry + permission/approval gate
  Context builder + model router
        |
        +------ Inference Runtime
        |         Transformers/PyTorch first; vLLM when GPU allows
        |         interchangeable model adapters; no GGUF dependency
        |
        +------ Retrieval
        |         document parsing -> chunking -> embeddings -> search
        |
        +------ Coding Workspace
        |         repository snapshot -> patch proposal -> tests/build
        |         diff review -> user approval -> backup/rollback
        |
        +------ Model Lab
                  dataset provenance -> validation -> training
                  evaluation -> model card -> version registry
```

## Core boundaries

1. **Client**: presentation, local preferences, file selection, explicit approvals. It must not contain server secrets or pretend to execute remote tools locally.
2. **Gateway**: HTTPS only, authentication, request size/time limits, per-user quotas, model allow-list, redacted operational logs.
3. **Orchestrator**: creates a validated dependency graph, passes only declared dependency outputs, records agent inputs/outputs, supports cancellation and bounded retries. The Android graph validates unknown dependencies, duplicate IDs and cycles, then schedules tasks in deterministic topological order. Independent branches run concurrently only when every selected provider explicitly opts in; local providers remain sequential. The Models UI can route specialist roles to distinct HTTPS deployments. Separate provider endpoints do not themselves create independent PYZ foundation models.
4. **Provider interface**: model-agnostic contract. A provider declares capabilities (chat, streaming, tools, vision, embeddings) instead of assuming all models support all features.
5. **Tool engine**: allow-listed tools with schemas, timeouts, least privilege, and approval before writes, builds, publishing, or external side effects.
6. **Workspace engine**: immutable project snapshot, patch/diff, static checks, tests, build, user approval, backup, rollback.
7. **Model Lab**: dataset and model lineage, reproducible training arguments, held-out evaluation, regression gates. LoRA adapters are not a new foundation model.

## API contract (initial)

- `POST /v1/chat/completions`: OpenAI-compatible request/response shape for chat. Initial Android adapter currently uses non-streaming `choices[0].message.content`.
- `GET /health`: readiness only; must not expose secrets, filesystem paths, or model internals.
- `GET /v1/models`: only models explicitly enabled by the deployment.
- Authenticated `GET /v1/tools` and `POST /v1/tools/{tool_name}` expose allow-listed tools (bounded calculator and unit converter).
- Experimental authenticated `POST /v1/agent/completions` provides a strict-JSON model/tool loop with at most three calls per request. Android can opt in by configuring this endpoint and displays registered tool names plus success/failure flags. It is not native OpenAI tool-call streaming and has not yet been evaluated against a real model.
- Future: `POST /v1/responses` for streaming; `POST /v1/embeddings`; file upload and job APIs.

The Android app supports a configured HTTPS Chat Completions endpoint and bearer-token authentication; the token is encrypted at rest with Android Keystore. The initial FastAPI gateway prototype validates bearer tokens, enforces a model alias allow-list, limits message sizes and output tokens, applies a process-local sliding-window request limit, and bounds active inference admission. The limiter is global to the configured token and does not coordinate multiple server workers. The gateway still does not support streaming, native OpenAI tool-call payloads, vision payloads, or embeddings. The separate agent endpoint is integrated into the Android client, but reliability with real models remains unverified. It is not hardened for public production; deploy only behind trusted HTTPS and restricted network access.

## Agent execution contract

Each run has a run ID, validated task graph, cancellation token, and structured outputs. Tasks may declare dependencies; each task receives only outputs from those dependencies, rather than every unrelated prior answer. The orchestrator supports an explicit role-to-provider map and executes independent branches concurrently only when all providers declare concurrency support. The Models UI configures per-role HTTPS endpoints, model aliases and separately encrypted bearer tokens. The default agent graph runs Planner first, UI Designer and Android Developer in parallel when supported, then Reviewer → Bug Fixer → Build Agent. A role may propose work but cannot silently write files or publish. Reviewer checks the plan and patch; the user approves side effects. Failures are preserved as failures, not rewritten as success.

## Coding agent lifecycle

Current Android implementation: import a ZIP workspace, build bounded source context, request a one- or multi-file replacement proposal, validate strict JSON paths, preview every changed file, require an explicit apply action, compare the original file contents again, persist backups, and roll back earlier writes if a later write fails. It does not yet create an immutable VCS snapshot, render a unified diff, or execute Gradle/tests in an isolated worker.

1. Select a repository or import a project snapshot.
2. Index source files and project metadata; exclude secrets, build outputs, and oversized/binary files.
3. Produce a plan with files and acceptance tests.
4. Generate a patch against the immutable snapshot.
5. Validate patch paths and reject traversal, generated secrets, and unexpected binary changes.
6. Show unified diff and risk summary.
7. Run permitted tests/build in an isolated worker with resource limits.
8. Present logs and results; require approval before applying patch.
9. Back up changed files and support rollback.

## Model strategy without GGUF

- **First server runtime**: Hugging Face Transformers + PyTorch for the simplest portable baseline and broad model compatibility.
- **GPU serving**: evaluate vLLM when a supported NVIDIA GPU and sufficient VRAM are available. It is an optimization, not a prerequisite.
- **Small/CPU fallback**: Transformers CPU inference is possible but may be slow; do not market it as fast.
- **Model selection**: use models with compatible licenses, documented context limits, and hardware requirements. The model is selected by deployment configuration, not hard-coded into the Android app.
- **Independent PYZ weights**: begin with controlled LoRA experiments and carefully licensed data. A future from-scratch foundation model is a separate research program requiring substantial compute and data.

## Deployment tiers

- **Tier 0 — CI only**: GitHub Actions validates source, tests and builds APK. CI runners are ephemeral; they are not a persistent inference server.
- **Tier 1 — free/limited experiments**: temporary notebook or hosted runtime for short experiments, with quotas, idle shutdown, no uptime promise, and no private data unless the service's terms and privacy are suitable.
- **Tier 2 — private server**: user-controlled GPU/CPU host, HTTPS gateway, authentication, quotas, monitoring, backups and model cache.
- **Tier 3 — scalable service**: separate gateway, inference workers, queue, retrieval store, model registry, observability and autoscaling.

No free tier should be assumed to provide unlimited, always-on GPU inference. The client must remain useful when the server is unavailable.

## Release gates

- No feature is marked complete until implementation, tests and CI evidence exist.
- No model is called "PYZ-trained" unless the exact artifact, base lineage, dataset version, training run and evaluation are recorded.
- Compare base and adapted model on the same held-out prompts and decoding settings.
- Report quality, latency, memory, failure cases and limitations.
- Never use training loss alone as proof of capability.
