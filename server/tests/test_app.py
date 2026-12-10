import pytest
from fastapi.testclient import TestClient

from app import PromptTooLongError, configured_input_cap, configured_token_cap, create_app


TOKEN = "test-token-that-is-long-enough-123456"


class FakeRuntime:
    loaded = True

    def __init__(self, answer="PYZ test response"):
        self.calls = []
        self.answer = answer

    def load(self):
        self.loaded = True

    def generate(self, messages, max_tokens, temperature):
        self.calls.append((messages, max_tokens, temperature))
        if isinstance(self.answer, Exception):
            raise self.answer
        return self.answer


@pytest.fixture
def runtime():
    return FakeRuntime()


@pytest.fixture
def client(runtime):
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as test_client:
        yield test_client


def auth():
    return {"Authorization": f"Bearer {TOKEN}"}


def valid_payload():
    return {
        "model": "pyz",
        "messages": [{"role": "user", "content": "Hello PYZ"}],
        "max_tokens": 64,
    }


def test_health_does_not_expose_secrets(client):
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json() == {"status": "ok", "model_loaded": True}
    assert TOKEN not in response.text


def test_chat_requires_bearer_token(client):
    response = client.post("/v1/chat/completions", json=valid_payload())
    assert response.status_code == 401


def test_models_requires_bearer_token(client):
    response = client.get("/v1/models")
    assert response.status_code == 401


def test_chat_returns_openai_compatible_shape(client, runtime):
    response = client.post(
        "/v1/chat/completions", json=valid_payload(), headers=auth()
    )
    assert response.status_code == 200
    body = response.json()
    assert body["object"] == "chat.completion"
    assert body["choices"][0]["message"]["content"] == "PYZ test response"
    assert runtime.calls[0][1] == 64


def test_unknown_model_is_rejected(client, runtime):
    payload = valid_payload()
    payload["model"] = "not-enabled"
    response = client.post(
        "/v1/chat/completions", json=payload, headers=auth()
    )
    assert response.status_code == 404
    assert runtime.calls == []


def test_streaming_is_rejected(client):
    payload = valid_payload()
    payload["stream"] = True
    response = client.post(
        "/v1/chat/completions", json=payload, headers=auth()
    )
    assert response.status_code == 422


def test_request_limits_are_enforced(client):
    payload = valid_payload()
    payload["max_tokens"] = 5000
    response = client.post(
        "/v1/chat/completions", json=payload, headers=auth()
    )
    assert response.status_code == 422


def test_user_message_is_required(client, runtime):
    payload = {"model": "pyz", "messages": [{"role": "system", "content": "Only system"}]}
    response = client.post(
        "/v1/chat/completions", json=payload, headers=auth()
    )
    assert response.status_code == 422
    assert runtime.calls == []


def test_model_list_is_allowlisted(client):
    response = client.get("/v1/models", headers=auth())
    assert response.status_code == 200
    assert [item["id"] for item in response.json()["data"]] == ["pyz"]


def test_authenticated_requests_are_rate_limited(runtime):
    app = create_app(runtime=runtime, token=TOKEN, request_limit=2, rate_window_seconds=60)
    with TestClient(app) as test_client:
        assert test_client.get("/v1/models", headers=auth()).status_code == 200
        assert test_client.get("/v1/models", headers=auth()).status_code == 200
        limited = test_client.get("/v1/models", headers=auth())
        assert limited.status_code == 429
        assert int(limited.headers["Retry-After"]) >= 1


def test_invalid_credentials_do_not_consume_rate_limit(runtime):
    app = create_app(runtime=runtime, token=TOKEN, request_limit=1, rate_window_seconds=60)
    with TestClient(app) as test_client:
        assert test_client.get("/v1/models").status_code == 401
        assert test_client.get("/v1/models", headers=auth()).status_code == 200


def test_invalid_rate_limit_configuration_is_rejected(runtime):
    with pytest.raises(ValueError):
        create_app(runtime=runtime, token=TOKEN, request_limit=0)


def test_generation_token_cap_is_enforced(runtime, monkeypatch):
    monkeypatch.setenv("PYZ_MAX_NEW_TOKENS", "12")
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as test_client:
        response = test_client.post(
            "/v1/chat/completions", json=valid_payload(), headers=auth()
        )
    assert response.status_code == 200
    assert runtime.calls[0][1] == 12


def test_invalid_generation_token_cap_uses_safe_default(runtime, monkeypatch):
    monkeypatch.setenv("PYZ_MAX_NEW_TOKENS", "not-a-number")
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as test_client:
        response = test_client.post(
            "/v1/chat/completions", json=valid_payload(), headers=auth()
        )
    assert response.status_code == 200
    assert runtime.calls[0][1] == 64


def test_input_token_cap_is_clamped(monkeypatch):
    monkeypatch.setenv("PYZ_MAX_INPUT_TOKENS", "999999")
    assert configured_input_cap() == 32768


def test_input_token_cap_uses_safe_default(monkeypatch):
    monkeypatch.setenv("PYZ_MAX_INPUT_TOKENS", "bad")
    assert configured_input_cap() == 8192


def test_output_token_cap_is_clamped(monkeypatch):
    monkeypatch.setenv("PYZ_MAX_NEW_TOKENS", "999999")
    assert configured_token_cap() == 1024


def test_oversized_prompt_returns_413_without_leaking_details(runtime):
    runtime.answer = PromptTooLongError("prompt exceeded configured token budget")
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as test_client:
        response = test_client.post(
            "/v1/chat/completions", json=valid_payload(), headers=auth()
        )
    assert response.status_code == 413
    assert "token budget" in response.json()["detail"]


def test_inference_errors_are_sanitized(runtime):
    runtime.answer = RuntimeError("private model path and secret")
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as test_client:
        response = test_client.post(
            "/v1/chat/completions", json=valid_payload(), headers=auth()
        )
    assert response.status_code == 503
    assert response.json()["detail"] == "Inference failed"
    assert "private model path" not in response.text


def test_empty_model_answer_is_rejected(runtime):
    runtime.answer = "  "
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as test_client:
        response = test_client.post(
            "/v1/chat/completions", json=valid_payload(), headers=auth()
        )
    assert response.status_code == 503
    assert response.json()["detail"] == "Model returned an empty answer"
