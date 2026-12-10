import pytest
from fastapi.testclient import TestClient

from app import create_app
from tools import ToolInputError, calculate, execute_tool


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
        ("2 + 3 * 4", 14),
        ("(10 - 4) / 2", 3),
        ("2 ** 5", 32),
        ("-3 + +8", 5),
        ("17 // 5", 3),
        ("17 % 5", 2),
    ],
)
def test_calculator_supports_basic_arithmetic(expression, expected):
    assert calculate(expression)["result"] == expected


@pytest.mark.parametrize(
    "expression",
    [
        "",
        "1 / 0",
        "open('secret.txt')",
        "__import__('os').system('id')",
        "x + 1",
        "[1, 2, 3]",
        "2 ** 13",
        "1" * 300,
    ],
)
def test_calculator_rejects_unsafe_or_out_of_bounds_input(expression):
    with pytest.raises(ToolInputError):
        calculate(expression)


def test_calculator_rejects_non_finite_result():
    with pytest.raises(ToolInputError):
        calculate("1e308 * 1e308")


def test_execute_tool_requires_exact_allowlisted_arguments():
    assert execute_tool("calculator", {"expression": "6 * 7"})["result"] == 42
    with pytest.raises(ToolInputError):
        execute_tool("shell", {"command": "whoami"})
    with pytest.raises(ToolInputError):
        execute_tool("calculator", {"expression": "1+1", "extra": True})


def test_tool_catalog_and_execution_require_authentication():
    with TestClient(create_app(runtime=FakeRuntime(), token=TOKEN)) as client:
        assert client.get("/v1/tools").status_code == 401
        assert client.post(
            "/v1/tools/calculator", json={"expression": "2+2"}
        ).status_code == 401


def test_authenticated_client_can_discover_and_run_calculator():
    with TestClient(create_app(runtime=FakeRuntime(), token=TOKEN)) as client:
        catalog = client.get("/v1/tools", headers=auth())
        assert catalog.status_code == 200
        assert [item["name"] for item in catalog.json()["data"]] == ["calculator"]

        result = client.post(
            "/v1/tools/calculator",
            json={"expression": "(8 + 4) * 3"},
            headers=auth(),
        )
        assert result.status_code == 200
        assert result.json()["result"]["result"] == 36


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
