# PYZ GPU deployment on Modal

This adapter runs the existing authenticated PYZ FastAPI gateway on a serverless
NVIDIA L4 GPU and preserves the Android app's OpenAI-compatible endpoint shape.

## What this does

- Uses the existing `server/app.py` gateway; it does not replace it.
- Requests one NVIDIA L4 GPU (24 GB VRAM class).
- Loads the model named by `MODEL_ID` using the existing Transformers runtime.
- Exposes `/health`, `/v1/models`, and `/v1/chat/completions`.
- Keeps bearer-token authentication and request limits from the gateway.
- Scales down after idle time; the endpoint is not guaranteed to be continuously warm.

An L4 is a starting point for testing small/medium open-weight models, not a guarantee
that an arbitrary model will fit. Model size, precision, context length, and KV cache
all affect VRAM. The repository does not currently contain trained PYZ foundation
weights.

## Required cloud secret

Create a Modal Secret named `pyz-runtime` with:

- `PYZ_API_TOKEN`: a randomly generated secret with at least 24 characters.
- `MODEL_ID`: a Hugging Face model ID whose license and access terms permit this use.

Optional keys:

- `PYZ_MODEL_NAME`: defaults to `pyz`.
- `PYZ_MAX_NEW_TOKENS`: defaults to `512`, capped by the gateway at `1024`.

Never put these values in GitHub source files, commits, issue comments, or Android
screenshots. Do not share the Modal deployment token or PYZ bearer token in chat.

## Deploy

From the repository root, in an environment where the Modal CLI is installed and
authenticated:

```bash
python -m pip install -r server/requirements-modal.txt
modal deploy server/modal_app.py
```

Modal prints the deployed web URL. Configure the Android Models screen with:

- Endpoint: the deployed URL followed by `/v1/chat/completions`
- Model alias: the value of `PYZ_MODEL_NAME`, normally `pyz`
- Bearer token: the value of `PYZ_API_TOKEN`

Use HTTPS only. Keep the deployment private to trusted users and rotate the token if
it is exposed.

## Cost and account safety

Modal's Starter plan currently advertises a monthly compute-credit allowance, but it
is usage-metered and usage beyond included credits can be billed. Credit availability,
GPU prices, eligibility, and terms can change. This is not an unlimited free GPU server.
Have a parent or guardian review the provider's age requirements, account terms, and
billing controls before any account or deployment is created. Do not add a payment
method or enable paid usage without their approval.

The adapter sets one maximum container and a short idle scale-down window, but these
settings are not a substitute for a provider-side spending limit. Confirm the current
provider budget controls before deployment.

## Validation and limitations

GitHub CI can validate Python syntax and gateway tests, but cannot verify a live GPU,
cloud account, model download, model license, or inference quality. The endpoint is
not deployed by this commit. A real deployment still requires a provider account,
a secret created by its owner, and a selected model.

The gateway currently rejects streaming requests. Android must use its existing
non-streaming provider until end-to-end SSE support is implemented.
