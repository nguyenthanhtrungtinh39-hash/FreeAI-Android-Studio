# PYZ Server Runtime — planned deployment boundary

The Android client currently speaks a non-streaming OpenAI-compatible `/v1/chat/completions` endpoint over HTTPS. This folder documents the intended server contract; it is not yet a deployable inference service.

## Before a server is exposed

The server implementation must include:
- authentication supported by the Android client,
- HTTPS termination and trusted certificates,
- request and output limits,
- model allow-list and explicit model license metadata,
- health/readiness endpoints,
- timeouts, cancellation, quotas and redacted logs,
- no public exposure before authentication is verified.

## Runtime direction

Use Transformers + PyTorch as the portable first implementation, then benchmark vLLM on supported GPU hardware. GGUF is not required by this server-first architecture.

A free notebook session can be used for temporary experiments, but it is not a persistent production host. GitHub Actions is for CI/build, not model serving.

See [PYZ Architecture v2](../docs/PYZ_ARCHITECTURE_V2.md) and [Free Compute Strategy](../docs/FREE_COMPUTE_STRATEGY.md).
