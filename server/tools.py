"""Small, explicit tool registry for the PYZ server.

Tools are allow-listed Python functions. No eval/exec, shell, filesystem, or
network access is exposed through this registry.
"""
from __future__ import annotations

import ast
import math
import operator
from typing import Any


class ToolInputError(ValueError):
    """Raised when a tool name or input is invalid."""


MAX_EXPRESSION_CHARS = 256
MAX_AST_NODES = 64
MAX_INTEGER_BITS = 4096
MAX_ABS_RESULT = 1e100

_BINARY_OPERATORS = {
    ast.Add: operator.add,
    ast.Sub: operator.sub,
    ast.Mult: operator.mul,
    ast.Div: operator.truediv,
    ast.FloorDiv: operator.floordiv,
    ast.Mod: operator.mod,
    ast.Pow: operator.pow,
}
_UNARY_OPERATORS = {
    ast.UAdd: operator.pos,
    ast.USub: operator.neg,
}


def _validate_number(value: Any) -> int | float:
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise ToolInputError("Only numeric values are allowed")
    if isinstance(value, int):
        if value.bit_length() > MAX_INTEGER_BITS:
            raise ToolInputError("Integer result is too large")
    elif not math.isfinite(value):
        raise ToolInputError("Non-finite numbers are not allowed")
    if abs(value) > MAX_ABS_RESULT:
        raise ToolInputError("Numeric result exceeds the allowed range")
    return value


def _evaluate_node(node: ast.AST) -> int | float:
    if isinstance(node, ast.Expression):
        return _evaluate_node(node.body)
    if isinstance(node, ast.Constant):
        return _validate_number(node.value)
    if isinstance(node, ast.UnaryOp) and type(node.op) in _UNARY_OPERATORS:
        return _validate_number(_UNARY_OPERATORS[type(node.op)](_evaluate_node(node.operand)))
    if isinstance(node, ast.BinOp) and type(node.op) in _BINARY_OPERATORS:
        left = _evaluate_node(node.left)
        right = _evaluate_node(node.right)
        if isinstance(node.op, ast.Pow) and abs(right) > 12:
            raise ToolInputError("Exponent magnitude must not exceed 12")
        try:
            result = _BINARY_OPERATORS[type(node.op)](left, right)
        except ZeroDivisionError as exc:
            raise ToolInputError("Division by zero is not allowed") from exc
        except (OverflowError, ValueError) as exc:
            raise ToolInputError("Expression is outside the supported numeric range") from exc
        return _validate_number(result)
    raise ToolInputError("Only basic arithmetic expressions are supported")


def calculate(expression: str) -> dict[str, Any]:
    """Evaluate bounded arithmetic without evaluating arbitrary Python code."""
    if not isinstance(expression, str) or not expression.strip():
        raise ToolInputError("expression must be a non-empty string")
    if len(expression) > MAX_EXPRESSION_CHARS:
        raise ToolInputError("expression is too long")
    try:
        parsed = ast.parse(expression, mode="eval")
    except (SyntaxError, ValueError) as exc:
        raise ToolInputError("expression is not valid arithmetic") from exc
    if sum(1 for _ in ast.walk(parsed)) > MAX_AST_NODES:
        raise ToolInputError("expression is too complex")
    result = _evaluate_node(parsed)
    return {"expression": expression, "result": result}


TOOL_CATALOG = [
    {
        "name": "calculator",
        "description": "Evaluate a bounded basic arithmetic expression.",
        "input_schema": {
            "type": "object",
            "properties": {
                "expression": {
                    "type": "string",
                    "description": "Arithmetic using numbers, parentheses, +, -, *, /, //, %, and **.",
                    "maxLength": MAX_EXPRESSION_CHARS,
                }
            },
            "required": ["expression"],
            "additionalProperties": False,
        },
    }
]


def execute_tool(name: str, arguments: dict[str, Any]) -> dict[str, Any]:
    if name != "calculator":
        raise ToolInputError("Unknown tool")
    if not isinstance(arguments, dict) or set(arguments) != {"expression"}:
        raise ToolInputError("calculator requires exactly one expression field")
    return calculate(arguments["expression"])
