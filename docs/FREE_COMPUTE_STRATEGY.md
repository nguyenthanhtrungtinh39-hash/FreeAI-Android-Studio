# PYZ Free Compute Strategy

## What free resources can and cannot do

| Resource | Good use | Not a reliable use |
|---|---|---|
| GitHub Actions hosted runners | Unit tests, lint, APK builds, dataset checks, small CPU tests | Persistent GPU inference or long-running training |
| Hugging Face ZeroGPU | Short shared-GPU experiments and public demos within daily quota | Private, always-on OpenAI-compatible inference for the Android app |
| Temporary notebook GPU sessions | Short LoRA experiments, compatibility tests, benchmark runs | Always-on production endpoint |
| Free application hosting | API/control-plane prototypes within quotas | Guaranteed GPU model serving |
| Android phone | Client UI, file selection, approvals, small utilities | Training or hosting a large model |

Free quotas, GPU availability, idle limits, and terms change. Re-check the provider's current rules before deploying. Never build the architecture around a promise of unlimited free GPU.

## Zero-cost GPU decision

The preferred experiment-only GPU option is Hugging Face Spaces ZeroGPU because it advertises shared GPU access on eligible free personal accounts. Its documented free-account quota is limited (currently 5 minutes of GPU use per day), and the hosting model is Gradio-only. It is therefore useful for a small demo, a short compatibility check, or occasional model experiments—not a dependable inference backend for PYZ's Android client.

The current Android provider expects an authenticated OpenAI-compatible FastAPI endpoint. A ZeroGPU Gradio Space is not a drop-in replacement. Do not expose a public demo as the production chat endpoint or send private conversations, source code, credentials, or personal data to it. A future integration must explicitly handle authentication, privacy, quota exhaustion, queue delays, and conversion between the Gradio API and the app's expected response format.

**No-cost operating rule:** do not deploy or activate paid GPU resources, add a payment method, enable pay-as-you-go billing, or rely on introductory credits. Keep the Modal adapter optional and undeployed. If no genuinely free compute is available, keep the server disabled and use local/CPU functionality for development rather than silently incurring charges.

## Initial implementation sequence

1. Keep GitHub Actions as the source-quality and APK-build gate.
2. Keep the Android app's backend boundary; do not make a model download mandatory.
3. Keep the authenticated PYZ gateway as the stable interface, but do not publish it without trusted HTTPS and access controls.
4. Use a temporary shared GPU only for short, non-sensitive experiments; record quota and queue limitations in benchmark results.
5. Use a Transformers/PyTorch inference service with an explicit model ID and health/readiness checks when suitable compute is available.
6. Run any temporary GPU experiment without private user data and do not promise uptime.
7. Store model artifacts and datasets with version, license, checksum, training metadata, and evaluation report.

## Cost and privacy guardrails

- No third-party commercial AI inference API is required by the architecture.
- Self-hosting still consumes compute, storage, bandwidth and power.
- A free tier is quota-limited and can change; "free tier" does not mean unlimited.
- Do not put personal chats, credentials, API tokens, or private repositories into public notebooks or public demos.
- Never expose a server with no authentication to the public Internet.
- Do not commit model weights, tokens, datasets with unclear rights, or user-private files to Git.
- Do not enable paid overages or automatic top-ups for this project.
