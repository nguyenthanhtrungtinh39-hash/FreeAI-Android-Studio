"""Modal GPU deployment adapter for the existing PYZ OpenAI-compatible gateway.

Create a Modal Secret named "pyz-runtime" containing:
  PYZ_API_TOKEN (at least 24 random characters)
  MODEL_ID (approved Hugging Face model ID or mounted model path)
Optional:
  PYZ_MODEL_NAME (default: pyz)
  PYZ_MAX_NEW_TOKENS (default: 512)

Deploy from the repository root with: modal deploy server/modal_app.py
"""
from __future__ import annotations

import sys

import modal

APP_NAME = "pyz-gpu-gateway"
SERVER_DIR = "/root/server"

image = (
    modal.Image.debian_slim(python_version="3.11")
    .pip_install(
        "fastapi>=0.115,<1",
        "uvicorn[standard]>=0.30,<1",
        "pydantic>=2.8,<3",
        "transformers>=4.45,<5",
        "accelerate>=0.34,<2",
        "torch>=2.2",
    )
    .add_local_dir("server", remote_path=SERVER_DIR)
)

modal_app = modal.App(APP_NAME, image=image)


@modal_app.function(
    gpu="L4",
    timeout=900,
    scaledown_window=120,
    max_containers=1,
    secrets=[modal.Secret.from_name("pyz-runtime")],
)
@modal.asgi_app()
def serve():
    """Expose the existing FastAPI gateway on a serverless NVIDIA L4 GPU."""
    if SERVER_DIR not in sys.path:
        sys.path.insert(0, SERVER_DIR)

    from app import create_app

    return create_app()
