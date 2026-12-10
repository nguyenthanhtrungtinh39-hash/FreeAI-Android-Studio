# PYZ Server Runtime

This directory contains a minimal authenticated Transformers/PyTorch inference gateway. It is an initial self-hosted prototype, not a production-scale service and not a claim that PYZ foundation weights already exist.

## Runtime

- `POST /v1/chat/completions` for non-streaming chat completion without automatic tool selection.
- Authenticated `POST /v1/agent/completions` for a bounded server-side model/tool loop (maximum three tool calls per request). Plain-text model responses are returned as final answers; tool requests must use the strict JSON action schema, and only registered tools execute.
- Authenticated `GET /v1/models` returns the configured model alias.
- `GET /health` exposes only a minimal readiness state.
- Transformers + PyTorch loads the model configured by `MODEL_ID`.
- The public alias defaults to `pyz` and can be changed with `PYZ_MODEL_NAME`.
- Chat and model-list endpoints require bearer authentication.
- The Android client supports an optional bearer token, stored encrypted with Android Keystore-backed AES/GCM.
- A process-local sliding-window rate limit defaults to 60 authenticated requests per 60 seconds.
- Inference admission is bounded; the default allows one active generation and returns HTTP 503 with `Retry-After` rather than building an unbounded in-process queue.
- Streaming is explicitly rejected; the current Android provider expects a complete JSON response.
- Prompt tokenization is bounded by `PYZ_MAX_INPUT_TOKENS` (default 8192, hard cap 32768); prompts that exceed the model context window are rejected with HTTP 413 rather than silently truncated or sent to generation.
- GPU loading selects BF16 when supported and FP16 otherwise; CPU fallback uses FP32. Model loading uses low-memory loading where supported, and generation runs in inference mode with KV caching. With Accelerate device dispatch, prompt tensors are placed on the input-embedding device rather than assuming the first arbitrary parameter is on the active device.

## Tool and agent API

Discover the allow-listed tools:

```bash
curl -H "Authorization: Bearer $PYZ_API_TOKEN" \
  https://YOUR_HOST/v1/tools
```

Run a deterministic conversion directly:

```bash
curl -X POST https://YOUR_HOST/v1/tools/unit_converter \
  -H "Authorization: Bearer $PYZ_API_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"value":72,"category":"temperature","from_unit":"f","to_unit":"c"}'
```

Run the experimental model/tool loop:

```bash
curl -X POST https://YOUR_HOST/v1/agent/completions \
  -H "Authorization: Bearer $PYZ_API_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"model":"pyz","messages":[{"role":"user","content":"Convert 72 F to C and explain briefly."}],"max_tool_calls":2}'
```

The tool execution endpoint rejects request bodies larger than 4 KiB. The agent endpoint asks the configured model for a strict JSON action. Only names in the server registry are executable; invalid tool names or arguments become tool errors, and the per-request call count is capped at three. A model may fail to follow the action format, so this experimental endpoint must be evaluated with the selected model before being exposed as a dependable assistant feature. The response includes a minimal `pyz_tool_trace` list (tool names and success flags) so clients can distinguish tool execution from a model claim. It does not provide shell access, arbitrary code execution, filesystem access, or network tools.

## Local setup

Use Python 3.11+ in a virtual environment:

```bash
python -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
export PYZ_API_TOKEN="$(python -c 'import secrets; print(secrets.token_hex(32))')"
export MODEL_ID="your-approved-huggingface-model-id"
export PYZ_MODEL_NAME="pyz"
export PYZ_MAX_INPUT_TOKENS="8192"
export PYZ_MAX_NEW_TOKENS="1024"  # Lower this value for slower or memory-constrained hosts
uvicorn app:app --host 127.0.0.1 --port 8000
```

For ordinary Android chat, configure a trusted HTTPS URL ending in `/v1/chat/completions`. To try bounded tool use from the existing Android provider, configure `/v1/agent/completions` instead; both return the same basic `choices[0].message.content` shape. The Android app displays registered tool names and success/failure flags from `pyz_tool_trace`; it does not display raw tool arguments or results. Use model alias `pyz` and the matching bearer token. The gateway is still a prototype: deploy behind trusted TLS, restrict network access, and add monitoring, token rotation/revocation, and host-level resource controls before public use.

Never commit `PYZ_API_TOKEN`, private model credentials, or personal chat data. Prefer a local model directory or a model whose license and access terms you have checked. The model is not bundled in the APK.

## Tests

```bash
python -m pip install -r requirements-test.txt
cd server
python -m pytest -q
```

GitHub Actions runs syntax checks and gateway tests, including mocked CPU/CUDA loader-policy tests, without downloading model weights. CI success does not prove that a particular model loads or performs well on real hardware.

## Current limitations

- Rate limiting is process-local and global to the one configured bearer token; multiple workers do not share counters. It is not a substitute for a shared gateway-level limiter.
- Prototype bearer-token auth only; no per-user identity, rotation flow, or revocation list.
- One authenticated `/v1/tools` catalog and `/v1/tools/{tool_name}` execution API is available for explicitly allow-listed tools: a bounded arithmetic calculator and a length/mass/time/temperature unit converter. The standard chat-completions endpoint remains tool-free. The separate agent endpoint can interpret a strict JSON tool action and execute only registered tools, then return the model's follow-up answer.
- No streaming, embeddings, RAG, or distributed workers.
- No model registry or automatic license verification.
- Health endpoint is a simple readiness indicator, not full observability.
- CPU inference may be slow. A temporary free GPU notebook is not an always-on host.
- The app currently uses a non-streaming HTTP response and a long read timeout.
- Input-token limits are a safety bound, not a promise that every model supports an 8192-token context; the selected model's own context window is enforced as well.
- The project has not yet deployed a persistent model server or performed a real model-quality evaluation.

See [PYZ Architecture v2](../docs/PYZ_ARCHITECTURE_V2.md) and [Free Compute Strategy](../docs/FREE_COMPUTE_STRATEGY.md).
