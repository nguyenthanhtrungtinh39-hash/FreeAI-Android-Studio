# PYZ Free Compute Strategy

## What free resources can and cannot do

| Resource | Good use | Not a reliable use |
|---|---|---|
| GitHub Actions hosted runners | Unit tests, lint, APK builds, dataset checks, small CPU tests | Persistent GPU inference or long-running training |
| Temporary notebook GPU sessions | Short LoRA experiments, compatibility tests, benchmark runs | Always-on production endpoint |
| Free application hosting | API/control-plane prototypes within quotas | Guaranteed GPU model serving |
| Android phone | Client UI, file selection, approvals, small utilities | Training or hosting a large model |

Free quotas, GPU availability, idle limits, and terms change. Re-check the provider's current rules before deploying. Never build the architecture around a promise of unlimited free GPU.

## Initial implementation sequence

1. Keep GitHub Actions as the source-quality and APK-build gate.
2. Keep the Android app's backend boundary; do not make a model download mandatory.
3. Add a secure PYZ gateway before public server deployment: bearer/session auth, HTTPS, quotas, request limits, model allow-list, and redacted logs.
4. Add a Transformers/PyTorch inference service with an explicit model ID and health/readiness checks.
5. Run the service only in a private/trusted environment until client authentication exists.
6. Use temporary GPU sessions for experiments, not for persistent user data or uptime guarantees.
7. Store model artifacts and datasets with version, license, checksum, training metadata, and evaluation report.

## Cost and privacy guardrails

- No third-party commercial AI inference API is required by the architecture.
- Self-hosting still consumes compute, storage, bandwidth and power.
- Do not put personal chats, credentials, API tokens, or private repositories into public notebooks.
- Never expose a server with no authentication to the public Internet.
- Do not commit model weights, tokens, datasets with unclear rights, or user-private files to Git.
