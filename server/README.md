# PYZ Server Runtime

This directory now contains a minimal, authenticated Transformers/PyTorch inference gateway. It is an initial self-hosted prototype, not a production-scale service and not a claim that a PYZ foundation model already exists.

## Runtime

- FastAPI endpoint: `POST /v1/chat/completions`
- Model listing: authenticated `GET /v1/models`
- Readiness: `GET /health` (returns only readiness state)
- Transformers + PyTorch loads the model configured by `MODEL_ID`.
- The public model alias defaults to `pyz` and can be changed with `PYZ_MODEL_NAME`.
- The client request format is compatible with the existing Android provider.
- Bearer authentication is required for chat and model-list endpoints.
- Streaming is explicitly rejected for now.

## Local setup

Use Python 3.11+ in a virtual environment:

```bash
python -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
export PYZ_API_TOKEN="$(python -c 'import secrets; print(secrets.token_hex(32))')"
export MODEL_ID="your-approved-huggingface-model-id"
export PYZ_MODEL_NAME="pyz"
uvicorn app:app --host 127.0.0.1 --port 8000
```

For Android access, configure the Android app with the HTTPS URL ending in `/v1/chat/completions`, model alias `pyz`, and the matching bearer token once client-side secure token storage and header support are added. Do not expose the current service publicly until that client work is complete and HTTPS is terminated by a trusted reverse proxy.

Never commit `PYZ_API_TOKEN`, private model credentials, or personal chat data. Prefer a local model directory or a model whose license and access terms you have checked. The model is not bundled in the APK.

## Tests

```bash
python -m pip install -r requirements-test.txt
cd server
python -m pytest -q
```

GitHub Actions runs syntax checks and gateway tests without downloading model weights. CI success does not prove that a particular model loads or performs well on a real GPU.

## Current limitations

- Prototype bearer-token auth only; no Android secure token entry/storage yet.
- No rate limiting, per-user quotas, queue, streaming, tool calls, embeddings, RAG, or distributed workers.
- No model registry or automatic license verification.
- Health endpoint is a simple readiness indicator, not full observability.
- Generation is synchronous; one runtime lock serializes generation inside a process.
- CPU inference may be slow. A temporary free GPU notebook is not an always-on host.
- Deploy behind HTTPS, restrict network access, set resource limits, and monitor the host. Do not treat this prototype as hardened public infrastructure.

GitHub Actions is used for CI and APK builds, not as a persistent inference server. No unlimited free GPU or continuous uptime is assumed.

See [PYZ Architecture v2](../docs/PYZ_ARCHITECTURE_V2.md) and [Free Compute Strategy](../docs/FREE_COMPUTE_STRATEGY.md).
