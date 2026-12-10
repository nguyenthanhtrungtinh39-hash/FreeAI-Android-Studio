"""Small, explicit tool registry for the PYZ server.

Tools are allow-listed Python functions. No eval/exec, shell, filesystem, or
network access is exposed through this registry.
"""
from __future__ import annotations

import ast
import math
import operator
from typing import Any, Callable

class ToolInputError(ValueError):
    """Raised when a tool name or input is invalid."""

MAX_EXPRESSION_CHARS = 256
MAX_AST_NODES = 64
MAX_INTEGER_BITS = 4096
MAX_ABS_RESULT = 1e100

_BINARY_OPERATORS = {
    ast.Add: operator.add, ast.Sub: operator.sub, ast.Mult: operator.mul,
    ast.Div: operator.truediv, ast.FloorDiv: operator.floordiv,
    ast.Mod: operator.mod, ast.Pow: operator.pow,
}
_UNARY_OPERATORS = {ast.UAdd: operator.pos, ast.USub: operator.neg}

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
        left, right = _evaluate_node(node.left), _evaluate_node(node.right)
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
    return {"expression": expression, "result": _evaluate_node(parsed)}

# Each unit is represented as (scale to base unit, offset to base unit).
# Temperature uses Celsius as base: base = value * scale + offset.
_UNIT_TABLE = {
    "length": {
        "mm": (0.001, 0.0), "cm": (0.01, 0.0), "m": (1.0, 0.0),
        "km": (1000.0, 0.0), "in": (0.0254, 0.0), "ft": (0.3048, 0.0),
        "yd": (0.9144, 0.0), "mi": (1609.344, 0.0),
    },
    "mass": {
        "mg": (0.000001, 0.0), "g": (0.001, 0.0), "kg": (1.0, 0.0),
        "t": (1000.0, 0.0), "oz": (0.028349523125, 0.0),
        "lb": (0.45359237, 0.0),
    },
    "time": {
        "ms": (0.001, 0.0), "s": (1.0, 0.0), "min": (60.0, 0.0),
        "h": (3600.0, 0.0), "day": (86400.0, 0.0),
    },
    "temperature": {
        "c": (1.0, 0.0), "f": (5.0 / 9.0, -32.0 * 5.0 / 9.0),
        "k": (1.0, -273.15),
    },
}

def convert_units(value: Any, category: str, from_unit: str, to_unit: str) -> dict[str, Any]:
    """Convert between supported units within one physical category."""
    number = _validate_number(value)
    if not isinstance(category, str) or category not in _UNIT_TABLE:
        raise ToolInputError("Unsupported unit category")
    if not isinstance(from_unit, str) or not isinstance(to_unit, str):
        raise ToolInputError("Unit names must be strings")
    units = _UNIT_TABLE[category]
    if from_unit not in units or to_unit not in units:
        raise ToolInputError("Unsupported unit for the selected category")
    if category == "temperature" and from_unit == "k" and number < 0:
        raise ToolInputError("Temperature below absolute zero is not allowed")
    base = number * units[from_unit][0] + units[from_unit][1]
    result = (base - units[to_unit][1]) / units[to_unit][0]
    _validate_number(result)
    if category == "temperature" and to_unit == "k" and result < 0:
        raise ToolInputError("Temperature below absolute zero is not allowed")
    return {
        "value": number, "category": category, "from_unit": from_unit,
        "to_unit": to_unit, "result": result,
    }

TOOL_CATALOG = [
    {
        "name": "calculator",
        "description": "Evaluate a bounded basic arithmetic expression.",
        "input_schema": {
            "type": "object",
            "properties": {"expression": {"type": "string", "maxLength": MAX_EXPRESSION_CHARS}},
            "required": ["expression"], "additionalProperties": False,
        },
    },
    {
        "name": "unit_converter",
        "description": "Convert length, mass, time, or temperature units using supported unit abbreviations.",
        "input_schema": {
            "type": "object",
            "properties": {
                "value": {"type": "number"},
                "category": {"type": "string", "enum": ["length", "mass", "time", "temperature"]},
                "from_unit": {"type": "string"},
                "to_unit": {"type": "string"},
            },
            "required": ["value", "category", "from_unit", "to_unit"],
            "additionalProperties": False,
        },
    },
]

_TOOL_HANDLERS: dict[str, tuple[set[str], Callable[..., dict[str, Any]]]] = {
    "calculator": ({"expression"}, lambda **kwargs: calculate(kwargs["expression"])),
    "unit_converter": (
        {"value", "category", "from_unit", "to_unit"},
        lambda **kwargs: convert_units(**kwargs),
    ),
}

def execute_tool(name: str, arguments: dict[str, Any]) -> dict[str, Any]:
    if not isinstance(name, str):
        raise ToolInputError("Tool name must be a string")
    handler = _TOOL_HANDLERS.get(name)
    if handler is None:
        raise ToolInputError("Unknown tool")
    required_fields, function = handler
    if not isinstance(arguments, dict) or set(arguments) != required_fields:
        raise ToolInputError(f"{name} received missing or unexpected arguments")
    try:
        return function(**arguments)
    except TypeError as exc:
        raise ToolInputError("Tool arguments have invalid types") from exc
