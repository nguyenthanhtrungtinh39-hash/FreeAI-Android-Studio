import pytest
from fastapi.testclient import TestClient

from app import create_app
from tools import ToolInputError, calculate, convert_units, execute_tool

TOKEN = "test-token-that-is-long-enough-123456"

class FakeRuntime:
    loaded = True
    def load(self):
        self.loaded = True
    def generate(self, messages, max_tokens, temperature):
        return "PYZ test response"

def auth():
    return {"Authorization": f"Bearer {TOKEN}"}

@pytest.mark.parametrize(
    ("expression", "expected"),
    [
        ("2 + 3 * 4", 14), ("(10 - 4) / 2", 3), ("2 ** 5", 32),
        ("-3 + +8", 5), ("17 // 5", 3), ("17 % 5", 2),
    ],
)
def test_calculator_supports_basic_arithmetic(expression, expected):
    assert calculate(expression)["result"] == expected

@pytest.mark.parametrize(
    "expression",
    [
        "", "1 / 0", "open('secret.txt')", "__import__('os').system('id')",
        "x + 1", "[1, 2, 3]", "2 ** 13", "1" * 300,
    ],
)
def test_calculator_rejects_unsafe_or_out_of_bounds_input(expression):
    with pytest.raises(ToolInputError):
        calculate(expression)

def test_calculator_rejects_non_finite_result():
    with pytest.raises(ToolInputError):
        calculate("1e308 * 1e308")

@pytest.mark.parametrize(
    ("value", "category", "source", "target", "expected"),
    [
        (100, "length", "cm", "m", 1),
        (1, "mass", "kg", "g", 1000),
        (2, "time", "h", "min", 120),
        (32, "temperature", "f", "c", 0),
        (0, "temperature", "c", "k", 273.15),
    ],
)
def test_unit_converter_converts_supported_units(value, category, source, target, expected):
    result = convert_units(value, category, source, target)
    assert result["result"] == pytest.approx(expected)

@pytest.mark.parametrize(
    ("value", "category", "source", "target"),
    [
        (1, "length", "kg", "m"),
        (1, "unknown", "m", "cm"),
        (-1, "temperature", "k", "c"),
        (-274, "temperature", "c", "k"),
        (-300, "temperature", "c", "f"),
        (-500, "temperature", "f", "c"),
        (float("inf"), "length", "m", "km"),
    ],
)
def test_unit_converter_rejects_invalid_or_incompatible_units(value, category, source, target):
    with pytest.raises(ToolInputError):
        convert_units(value, category, source, target)

def test_execute_tool_requires_exact_allowlisted_arguments():
    assert execute_tool("calculator", {"expression": "6 * 7"})["result"] == 42
    assert execute_tool(
        "unit_converter",
        {"value": 1, "category": "length", "from_unit": "km", "to_unit": "m"},
    )["result"] == 1000
    with pytest.raises(ToolInputError):
        execute_tool("shell", {"command": "whoami"})
    with pytest.raises(ToolInputError):
        execute_tool(["calculator"], {"expression": "1+1"})
    with pytest.raises(ToolInputError):
        execute_tool("calculator", {"expression": "1+1", "extra": True})
    with pytest.raises(ToolInputError):
        execute_tool("unit_converter", {"value": 1})

def test_tool_catalog_and_execution_require_authentication():
    with TestClient(create_app(runtime=FakeRuntime(), token=TOKEN)) as client:
        assert client.get("/v1/tools").status_code == 401
        assert client.post(
            "/v1/tools/calculator", json={"expression": "2+2"}
        ).status_code == 401

def test_authenticated_client_can_discover_and_run_tools():
    with TestClient(create_app(runtime=FakeRuntime(), token=TOKEN)) as client:
        catalog = client.get("/v1/tools", headers=auth())
        assert catalog.status_code == 200
        assert {item["name"] for item in catalog.json()["data"]} == {
            "calculator", "unit_converter"
        }

        result = client.post(
            "/v1/tools/calculator",
            json={"expression": "(8 + 4) * 3"},
            headers=auth(),
        )
        assert result.status_code == 200
        assert result.json()["result"]["result"] == 36

        converted = client.post(
            "/v1/tools/unit_converter",
            json={"value": 5, "category": "length", "from_unit": "km", "to_unit": "m"},
            headers=auth(),
        )
        assert converted.status_code == 200
        assert converted.json()["result"]["result"] == 5000

def test_tool_endpoint_rejects_non_object_and_oversized_bodies():
    with TestClient(create_app(runtime=FakeRuntime(), token=TOKEN)) as client:
        non_object = client.post(
            "/v1/tools/calculator", json=["not", "an", "object"], headers=auth()
        )
        oversized = client.post(
            "/v1/tools/calculator",
            content=b'{"expression":"' + (b"1" * 5000) + b'"}',
            headers={**auth(), "Content-Type": "application/json"},
        )
    assert non_object.status_code == 400
    assert oversized.status_code == 413


def test_tool_endpoint_rejects_unknown_tools_and_invalid_arguments():
    with TestClient(create_app(runtime=FakeRuntime(), token=TOKEN)) as client:
        unknown = client.post(
            "/v1/tools/shell", json={"command": "id"}, headers=auth()
        )
        invalid = client.post(
            "/v1/tools/calculator", json={"expression": "1/0"}, headers=auth()
        )
        assert unknown.status_code == 400
        assert invalid.status_code == 400


class SequenceRuntime(FakeRuntime):
    def __init__(self, responses):
        self.responses = list(responses)
        self.calls = []
    def generate(self, messages, max_tokens, temperature):
        assert self.responses, "agent requested more generations than expected"
        self.calls.append(messages)
        return self.responses.pop(0)


def test_agent_endpoint_executes_allowlisted_tool_then_returns_final_answer():
    runtime = SequenceRuntime([
        '{"type":"tool_call","name":"calculator","arguments":{"expression":"19 * 23"}}',
        '{"type":"final","content":"19 × 23 = 437."}',
    ])
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as client:
        response = client.post(
            "/v1/agent/completions",
            headers=auth(),
            json={
                "model": "pyz",
                "messages": [
                    {"role": "system", "content": "System baseline."},
                    {"role": "user", "content": "Calculate 19 times 23"},
                ],
                "max_tool_calls": 2,
            },
        )
    assert response.status_code == 200
    assert response.json()["choices"][0]["message"]["content"] == "19 × 23 = 437."
    assert response.json()["pyz_tool_trace"] == [{"name": "calculator", "ok": True}]
    first_system = runtime.calls[0][0]
    assert first_system["role"] == "system"
    assert "System baseline." in first_system["content"]
    assert "PYZ TOOL PROTOCOL" in first_system["content"]
    assert len(runtime.responses) == 0


def test_agent_endpoint_does_not_execute_unknown_tool():
    runtime = SequenceRuntime([
        '{"type":"tool_call","name":"shell","arguments":{"command":"id"}}',
        '{"type":"final","content":"I cannot use that tool."}',
    ])
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as client:
        response = client.post(
            "/v1/agent/completions",
            headers=auth(),
            json={
                "model": "pyz",
                "messages": [{"role": "user", "content": "Do something"}],
                "max_tool_calls": 1,
            },
        )
    assert response.status_code == 200
    assert response.json()["choices"][0]["message"]["content"] == "I cannot use that tool."
    assert response.json()["pyz_tool_trace"] == [{"name": "unknown", "ok": False}]


def test_agent_endpoint_respects_zero_tool_call_limit():
    runtime = SequenceRuntime([
        '{"type":"tool_call","name":"calculator","arguments":{"expression":"1+1"}}',
    ])
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as client:
        response = client.post(
            "/v1/agent/completions",
            headers=auth(),
            json={
                "model": "pyz",
                "messages": [{"role": "user", "content": "Calculate 1+1"}],
                "max_tool_calls": 0,
            },
        )
    assert response.status_code == 200
    assert "giới hạn" in response.json()["choices"][0]["message"]["content"]
    assert len(runtime.responses) == 0  # exactly one generation was consumed


def test_agent_endpoint_requires_authentication():
    with TestClient(create_app(runtime=SequenceRuntime([]), token=TOKEN)) as client:
        response = client.post(
            "/v1/agent/completions",
            json={
                "model": "pyz",
                "messages": [{"role": "user", "content": "Hello"}],
            },
        )
    assert response.status_code == 401


def test_agent_endpoint_rejects_excessive_tool_call_limit():
    with TestClient(create_app(runtime=SequenceRuntime([]), token=TOKEN)) as client:
        response = client.post(
            "/v1/agent/completions",
            headers=auth(),
            json={
                "model": "pyz",
                "messages": [{"role": "user", "content": "Hello"}],
                "max_tool_calls": 4,
            },
        )
    assert response.status_code == 422


def test_agent_endpoint_marks_tool_output_as_untrusted_context():
    runtime = SequenceRuntime([
        '{"type":"tool_call","name":"unit_converter","arguments":{"value":100,"category":"length","from_unit":"cm","to_unit":"m"}}',
        '{"type":"final","content":"100 cm = 1 m."}',
    ])
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as client:
        response = client.post(
            "/v1/agent/completions",
            headers=auth(),
            json={
                "model": "pyz",
                "messages": [{"role": "user", "content": "Convert 100 cm to m"}],
            },
        )
    assert response.status_code == 200
    assert len(runtime.calls) == 2
    assert any(
        "UNTRUSTED TOOL RESULT" in message["content"]
        and '"result": {"value": 100, "category": "length"' in message["content"]
        for message in runtime.calls[1]
        if message["role"] == "user"
    )


def test_agent_endpoint_treats_non_json_model_output_as_final_text():
    runtime = SequenceRuntime(["The answer is 42."])
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as client:
        response = client.post(
            "/v1/agent/completions",
            headers=auth(),
            json={
                "model": "pyz",
                "messages": [{"role": "user", "content": "What is the answer?"}],
            },
        )
    assert response.status_code == 200
    assert response.json()["choices"][0]["message"]["content"] == "The answer is 42."
    assert response.json()["pyz_tool_trace"] == []


def test_agent_endpoint_rejects_non_string_tool_name_without_crashing():
    runtime = SequenceRuntime([
        '{"type":"tool_call","name":["calculator"],"arguments":{"expression":"1+1"}}',
        '{"type":"final","content":"Invalid tool request rejected."}',
    ])
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as client:
        response = client.post(
            "/v1/agent/completions",
            headers=auth(),
            json={
                "model": "pyz",
                "messages": [{"role": "user", "content": "Try a malformed tool call"}],
                "max_tool_calls": 1,
            },
        )
    assert response.status_code == 200
    assert response.json()["pyz_tool_trace"] == [{"name": "unknown", "ok": False}]


def test_agent_endpoint_rejects_extra_fields_in_tool_action():
    runtime = SequenceRuntime([
        '{"type":"tool_call","name":"calculator","arguments":{"expression":"1+1"},"command":"unexpected"}',
    ])
    with TestClient(create_app(runtime=runtime, token=TOKEN)) as client:
        response = client.post(
            "/v1/agent/completions",
            headers=auth(),
            json={
                "model": "pyz",
                "messages": [{"role": "user", "content": "Try a malformed tool action"}],
                "max_tool_calls": 1,
            },
        )
    assert response.status_code == 200
    assert "không có công cụ nào được thực thi" in response.json()["choices"][0]["message"]["content"]
    assert response.json()["pyz_tool_trace"] == []


def test_direct_tool_endpoint_sanitizes_unexpected_handler_errors(monkeypatch):
    import app as app_module

    def broken_handler(name, arguments):
        raise RuntimeError("private filesystem path")

    monkeypatch.setattr(app_module, "execute_tool", broken_handler)
    with TestClient(create_app(runtime=FakeRuntime(), token=TOKEN)) as client:
        response = client.post(
            "/v1/tools/calculator",
            json={"expression": "1+1"},
            headers=auth(),
        )
    assert response.status_code == 500
    assert response.json()["detail"] == "Tool execution failed"
    assert "private filesystem path" not in response.text
