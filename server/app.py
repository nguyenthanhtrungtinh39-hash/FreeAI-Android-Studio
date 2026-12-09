"""Minimal authenticated, self-hosted OpenAI-compatible PYZ gateway.

Required environment:
  PYZ_API_TOKEN: long random bearer token (never commit it)
  MODEL_ID: Hugging Face model ID or local model directory
Optional:
  PYZ_MODEL_NAME: public model alias returned to clients (default: pyz)
  PYZ_MAX_NEW_TOKENS: hard generation cap (default: 512; max: 1024)
"""
from __future__ import annotations

import hmac
import os
import threading
import time
import uuid
from collections import deque
from contextlib import asynccontextmanager
from math import ceil
from typing import Literal, Protocol

from fastapi import Depends, FastAPI, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel, ConfigDict, Field, model_validator


class ChatMessage(BaseModel):
    model_config = ConfigDict(extra="forbid")
    role: Literal["system", "user", "assistant"]
    content: str = Field(min_length=1, max_length=20000)


class ChatCompletionRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    model: str = Field(min_length=1, max_length=128)
    messages: list[ChatMessage] = Field(min_length=1, max_length=64)
    temperature: float = Field(default=0.2, ge=0.0, le=2.0)
    max_tokens: int = Field(default=256, ge=1, le=1024)
    stream: bool = False

    @model_validator(mode="after")
    def validate_request(self):
        if self.stream:
            raise ValueError("streaming is not supported yet")
        if not any(message.role == "user" for message in self.messages):
            raise ValueError("at least one user message is required")
        if sum(len(message.content) for message in self.messages) > 60000:
            raise ValueError("combined message content exceeds 60000 characters")
        return self


class Runtime(Protocol):
    loaded: bool

    def load(self) -> None: ...
    def generate(self, messages: list[dict], max_tokens: int, temperature: float) -> str: ...


class SlidingWindowRateLimiter:
    """Thread-safe process-local limiter for the gateway's configured bearer token."""

    def __init__(self, limit: int, window_seconds: int):
        if limit < 1 or window_seconds < 1:
            raise ValueError("rate limit and window must be positive")
        self.limit = limit
        self.window_seconds = window_seconds
        self._timestamps = deque()
        self._lock = threading.Lock()

    def consume(self) -> int | None:
        now = time.monotonic()
        with self._lock:
            while self._timestamps and now - self._timestamps[0] >= self.window_seconds:
                self._timestamps.popleft()
            if len(self._timestamps) >= self.limit:
                wait = self.window_seconds - (now - self._timestamps[0])
                return max(1, ceil(wait))
            self._timestamps.append(now)
            return None


def configured_token_cap() -> int:
    """Parse and clamp the environment cap so bad config cannot create invalid generation args."""
    try:
        value = int(os.getenv("PYZ_MAX_NEW_TOKENS", "512"))
    except (TypeError, ValueError):
        value = 512
    return max(1, min(value, 1024))


class TransformersRuntime:
    """Lazy Transformers/PyTorch runtime; downloads only the configured model."""

    def __init__(self, model_id: str):
        self.model_id = model_id
        self.loaded = False
        self._lock = threading.Lock()
        self._model = None
        self._tokenizer = None
        self._device = "cpu"

    def load(self) -> None:
        import torch
        from transformers import AutoModelForCausalLM, AutoTokenizer

        self._device = "cuda" if torch.cuda.is_available() else "cpu"
        dtype = torch.float16 if self._device == "cuda" else torch.float32
        self._tokenizer = AutoTokenizer.from_pretrained(
            self.model_id, trust_remote_code=False
        )
        self._model = AutoModelForCausalLM.from_pretrained(
            self.model_id,
            torch_dtype=dtype,
            device_map="auto" if self._device == "cuda" else None,
            trust_remote_code=False,
        )
        if self._device == "cpu":
            self._model.to("cpu")
        self._model.eval()
        self.loaded = True

    def generate(self, messages: list[dict], max_tokens: int, temperature: float) -> str:
        import torch

        if not self.loaded or self._model is None or self._tokenizer is None:
            raise RuntimeError("model is not loaded")
        if self._tokenizer.chat_template is None:
            raise RuntimeError("selected tokenizer has no chat template")
        with self._lock:
            prompt = self._tokenizer.apply_chat_template(
                messages, tokenize=False, add_generation_prompt=True
            )
            inputs = self._tokenizer(prompt, return_tensors="pt")
            device = next(self._model.parameters()).device
            inputs = {key: value.to(device) for key, value in inputs.items()}
            options = {
                "max_new_tokens": max_tokens,
                "do_sample": temperature > 0,
                "pad_token_id": self._tokenizer.eos_token_id,
            }
            if temperature > 0:
                options["temperature"] = temperature
            with torch.inference_mode():
                output = self._model.generate(**inputs, **options)
            generated = output[0][inputs["input_ids"].shape[1]:]
            return self._tokenizer.decode(
                generated, skip_special_tokens=True
            ).strip()


def create_app(
    runtime: Runtime | None = None,
    token: str | None = None,
    request_limit: int = 60,
    rate_window_seconds: int = 60,
    max_concurrent_inferences: int = 1,
) -> FastAPI:
    if max_concurrent_inferences < 1:
        raise ValueError("max_concurrent_inferences must be positive")
    configured_token = token if token is not None else os.getenv("PYZ_API_TOKEN", "")
    model_alias = os.getenv("PYZ_MODEL_NAME", "pyz")
    model_id = os.getenv("MODEL_ID", "")
    active_runtime = runtime
    bearer = HTTPBearer(auto_error=False)
    rate_limiter = SlidingWindowRateLimiter(request_limit, rate_window_seconds)
    inference_slots = threading.BoundedSemaphore(max_concurrent_inferences)

    @asynccontextmanager
    async def lifespan(_app: FastAPI):
        nonlocal active_runtime
        if not configured_token or len(configured_token) < 24:
            raise RuntimeError("PYZ_API_TOKEN must contain at least 24 characters")
        if active_runtime is None:
            if not model_id:
                raise RuntimeError("MODEL_ID must name a local path or Hugging Face model")
            active_runtime = TransformersRuntime(model_id)
            active_runtime.load()
        yield

    app = FastAPI(title="PYZ Gateway", version="0.2.1", lifespan=lifespan)

    def require_bearer(
        credentials: HTTPAuthorizationCredentials | None = Depends(bearer),
    ) -> None:
        supplied = credentials.credentials if credentials else ""
        if not configured_token or not hmac.compare_digest(supplied, configured_token):
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Invalid or missing bearer token",
                headers={"WWW-Authenticate": "Bearer"},
            )
        retry_after = rate_limiter.consume()
        if retry_after is not None:
            raise HTTPException(
                status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                detail="Request rate limit exceeded",
                headers={"Retry-After": str(retry_after)},
            )

    @app.get("/health")
    def health():
        loaded = bool(active_runtime and active_runtime.loaded)
        return {"status": "ok" if loaded else "not_ready", "model_loaded": loaded}

    @app.get("/v1/models", dependencies=[Depends(require_bearer)])
    def models():
        return {
            "object": "list",
            "data": [{"id": model_alias, "object": "model", "owned_by": "pyz"}],
        }

    @app.post("/v1/chat/completions", dependencies=[Depends(require_bearer)])
    def chat_completions(request: ChatCompletionRequest):
        if request.model != model_alias:
            raise HTTPException(status_code=404, detail="Model is not enabled")
        if active_runtime is None or not active_runtime.loaded:
            raise HTTPException(status_code=503, detail="Model is not ready")
        if not inference_slots.acquire(blocking=False):
            raise HTTPException(
                status_code=503,
                detail="Inference capacity is busy; retry shortly",
                headers={"Retry-After": "1"},
            )
        try:
            try:
                answer = active_runtime.generate(
                    [message.model_dump() for message in request.messages],
                    min(request.max_tokens, configured_token_cap()),
                    request.temperature,
                )
            except Exception as exc:
                raise HTTPException(status_code=503, detail="Inference failed") from exc
        finally:
            inference_slots.release()
        if not answer:
            raise HTTPException(status_code=503, detail="Model returned an empty answer")
        now = int(time.time())
        return {
            "id": "chatcmpl-" + uuid.uuid4().hex,
            "object": "chat.completion",
            "created": now,
            "model": model_alias,
            "choices": [{
                "index": 0,
                "message": {"role": "assistant", "content": answer},
                "finish_reason": "stop",
            }],
        }

    return app


app = create_app()
