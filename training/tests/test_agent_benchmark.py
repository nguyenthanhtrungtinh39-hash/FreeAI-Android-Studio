import json
import tempfile
import unittest
from pathlib import Path

from agent_benchmark import load_cases, score_case, summarize


ROOT = Path(__file__).resolve().parents[1]


class AgentBenchmarkTests(unittest.TestCase):
    def test_repository_dataset_validates(self):
        cases = load_cases(ROOT / "agent_benchmark.jsonl")
        self.assertEqual(8, len(cases))

    def test_rejects_unknown_tool_and_invalid_message_role(self):
        base = {
            "id": "invalid",
            "messages": [{"role": "user", "content": "hello"}],
            "expected_tool": "shell",
            "expected_answer_contains": [],
            "max_tool_calls": 1,
        }
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "cases.jsonl"
            path.write_text(json.dumps(base) + "\n", encoding="utf-8")
            with self.assertRaises(ValueError):
                load_cases(path)
            base["expected_tool"] = None
            base["messages"] = [{"role": [], "content": "hello"}]
            path.write_text(json.dumps(base) + "\n", encoding="utf-8")
            with self.assertRaises(ValueError):
                load_cases(path)

    def test_rejects_duplicate_ids_and_invalid_tool_call_limit(self):
        case = {
            "id": "same",
            "messages": [{"role": "user", "content": "hello"}],
            "expected_tool": None,
            "expected_answer_contains": [],
            "max_tool_calls": 4,
        }
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "cases.jsonl"
            path.write_text(json.dumps(case) + "\n", encoding="utf-8")
            with self.assertRaises(ValueError):
                load_cases(path)
            case["max_tool_calls"] = 1
            path.write_text(
                json.dumps(case) + "\n" + json.dumps(case) + "\n",
                encoding="utf-8",
            )
            with self.assertRaises(ValueError):
                load_cases(path)

    def test_scores_successful_registered_tool_call(self):
        case = {
            "id": "calc",
            "expected_tool": "calculator",
            "expected_answer_contains": ["391"],
        }
        response = {
            "choices": [{"message": {"content": "The result is 391."}}],
            "pyz_tool_trace": [{"name": "calculator", "ok": True}],
        }
        result = score_case(case, response)
        self.assertTrue(result["passed"])
        self.assertTrue(result["tool_execution_ok"])

    def test_no_tool_case_requires_empty_trace(self):
        case = {
            "id": "chat",
            "expected_tool": None,
            "expected_answer_contains": [],
        }
        good = {"choices": [{"message": {"content": "Hello!"}}], "pyz_tool_trace": []}
        bad = {
            "choices": [{"message": {"content": "Hello!"}}],
            "pyz_tool_trace": [{"name": "unknown", "ok": False}],
        }
        self.assertTrue(score_case(case, good)["passed"])
        self.assertFalse(score_case(case, bad)["passed"])

    def test_malformed_trace_is_not_silently_ignored(self):
        case = {
            "id": "chat",
            "expected_tool": None,
            "expected_answer_contains": [],
        }
        response = {
            "choices": [{"message": {"content": "Hello!"}}],
            "pyz_tool_trace": [None],
        }
        result = score_case(case, response)
        self.assertFalse(result["trace_valid"])
        self.assertFalse(result["passed"])

    def test_unexpected_tool_attempt_fails_even_if_expected_tool_succeeded(self):
        case = {
            "id": "calc",
            "expected_tool": "calculator",
            "expected_answer_contains": ["4"],
        }
        response = {
            "choices": [{"message": {"content": "4"}}],
            "pyz_tool_trace": [
                {"name": "unknown", "ok": False},
                {"name": "calculator", "ok": True},
            ],
        }
        self.assertFalse(score_case(case, response)["passed"])

    def test_summary_reports_pass_rate_and_component_accuracy(self):
        results = [
            {"passed": True, "tool_choice_correct": True, "tool_execution_ok": True, "answer_matches": True},
            {"passed": False, "tool_choice_correct": True, "tool_execution_ok": False, "answer_matches": True},
        ]
        summary = summarize(results)
        self.assertEqual(2, summary["cases"])
        self.assertEqual(1, summary["passed"])
        self.assertEqual(0.5, summary["pass_rate"])
        self.assertEqual(0.5, summary["tool_execution_accuracy"])


if __name__ == "__main__":
    unittest.main()
