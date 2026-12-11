"""Dataset validation and scoring helpers for live PYZ agent smoke evaluations."""
import json
from pathlib import Path

ALLOWED_TOOLS = {"calculator", "unit_converter"}
ALLOWED_ROLES = {"system", "user", "assistant"}


def load_cases(path):
    cases = []
    seen_ids = set()
    for line_number, raw_line in enumerate(Path(path).read_text(encoding="utf-8").splitlines(), 1):
        if not raw_line.strip():
            continue
        try:
            case = json.loads(raw_line)
        except json.JSONDecodeError as exc:
            raise ValueError(f"line {line_number}: invalid JSON: {exc}") from exc
        if not isinstance(case, dict):
            raise ValueError(f"line {line_number}: case must be an object")
        required = {"id", "messages", "expected_tool", "expected_answer_contains", "max_tool_calls"}
        if set(case) != required:
            raise ValueError(f"line {line_number}: fields must be exactly {sorted(required)}")
        case_id = case["id"]
        if not isinstance(case_id, str) or not case_id.strip() or case_id in seen_ids:
            raise ValueError(f"line {line_number}: id must be non-empty and unique")
        seen_ids.add(case_id)
        messages = case["messages"]
        if not isinstance(messages, list) or not messages:
            raise ValueError(f"line {line_number}: messages must be a non-empty list")
        for message in messages:
            if (not isinstance(message, dict)
                    or set(message) != {"role", "content"}
                    or not isinstance(message["role"], str)
                    or message["role"] not in ALLOWED_ROLES
                    or not isinstance(message["content"], str)
                    or not message["content"].strip()):
                raise ValueError(f"line {line_number}: invalid message")
        expected_tool = case["expected_tool"]
        if expected_tool is not None and (
            not isinstance(expected_tool, str) or expected_tool not in ALLOWED_TOOLS
        ):
            raise ValueError(f"line {line_number}: unsupported expected_tool")
        expected_text = case["expected_answer_contains"]
        if (not isinstance(expected_text, list)
                or any(not isinstance(item, str) or not item for item in expected_text)):
            raise ValueError(f"line {line_number}: expected_answer_contains must be a list of strings")
        max_tool_calls = case["max_tool_calls"]
        if isinstance(max_tool_calls, bool) or not isinstance(max_tool_calls, int) or not 1 <= max_tool_calls <= 3:
            raise ValueError(f"line {line_number}: max_tool_calls must be between 1 and 3")
        cases.append(case)
    if not cases:
        raise ValueError("benchmark dataset is empty")
    return cases


def score_case(case, response):
    answer = ""
    trace = []
    trace_valid = True
    if isinstance(response, dict):
        choices = response.get("choices")
        if isinstance(choices, list) and choices and isinstance(choices[0], dict):
            message = choices[0].get("message")
            if isinstance(message, dict) and isinstance(message.get("content"), str):
                answer = message["content"]
        raw_trace = response.get("pyz_tool_trace", [])
        if not isinstance(raw_trace, list):
            trace_valid = False
        else:
            trace_valid = all(
                isinstance(item, dict)
                and set(item) == {"name", "ok"}
                and isinstance(item.get("name"), str)
                and isinstance(item.get("ok"), bool)
                for item in raw_trace
            )
            trace = raw_trace if trace_valid else []

    expected_tool = case["expected_tool"]
    if expected_tool is None:
        tool_choice_correct = len(trace) == 0
        tool_execution_ok = len(trace) == 0
    else:
        matching = [item for item in trace if item.get("name") == expected_tool]
        unexpected = any(item.get("name") != expected_tool for item in trace)
        tool_choice_correct = bool(matching) and not unexpected
        tool_execution_ok = any(item.get("ok") is True for item in matching) and not unexpected

    answer_matches = all(
        phrase.casefold() in answer.casefold()
        for phrase in case["expected_answer_contains"]
    )
    passed = trace_valid and bool(answer.strip()) and tool_choice_correct and tool_execution_ok and answer_matches
    return {
        "id": case["id"],
        "passed": passed,
        "tool_choice_correct": tool_choice_correct,
        "tool_execution_ok": tool_execution_ok,
        "answer_matches": answer_matches,
        "trace_valid": trace_valid,
        "answer": answer,
        "tool_trace": trace,
    }


def summarize(results):
    total = len(results)
    passed = sum(1 for result in results if result["passed"])
    return {
        "cases": total,
        "passed": passed,
        "failed": total - passed,
        "pass_rate": (passed / total) if total else 0.0,
        "tool_choice_accuracy": (
            sum(1 for result in results if result["tool_choice_correct"]) / total
            if total else 0.0
        ),
        "tool_execution_accuracy": (
            sum(1 for result in results if result["tool_execution_ok"]) / total
            if total else 0.0
        ),
        "answer_match_rate": (
            sum(1 for result in results if result["answer_matches"]) / total
            if total else 0.0
        ),
    }
