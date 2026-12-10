import json
import tempfile
import unittest
from pathlib import Path

from validate_benchmark import load_jsonl, validate_rows


class BenchmarkValidatorTests(unittest.TestCase):
    def valid_task(self, task_id="task-1", prompt="Explain this engineering problem clearly."):
        return {
            "id": task_id,
            "prompt": prompt,
            "category": "engineering",
            "rubric": ["Identifies the core issue", "Provides a valid solution"],
        }

    def test_valid_benchmark_passes(self):
        self.assertEqual(validate_rows([self.valid_task()]), [])

    def test_duplicate_ids_are_detected_after_whitespace_normalization(self):
        errors = validate_rows([
            self.valid_task("task-1"),
            self.valid_task(" task-1 ", "A different prompt with enough detail."),
        ])
        self.assertTrue(any("duplicate id" in error for error in errors))

    def test_duplicate_prompts_are_detected(self):
        task = self.valid_task()
        errors = validate_rows([task, dict(task, id="task-2")])
        self.assertTrue(any("duplicate prompt" in error for error in errors))

    def test_non_object_task_is_rejected(self):
        errors = validate_rows(["not-an-object"])
        self.assertTrue(any("expected an object" in error for error in errors))

    def test_empty_rubric_and_category_are_rejected(self):
        task = self.valid_task()
        task["rubric"] = [" ", 3]
        task["category"] = ""
        errors = validate_rows([task])
        self.assertTrue(any("category" in error for error in errors))
        self.assertTrue(any("rubric" in error for error in errors))

    def test_empty_benchmark_is_rejected(self):
        self.assertTrue(any("at least one task" in error for error in validate_rows([])))

    def test_invalid_json_line_is_reported(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "benchmark.jsonl"
            path.write_text('{"id": invalid}\n', encoding="utf-8")
            rows, errors = load_jsonl(path)
            self.assertEqual(rows, [])
            self.assertTrue(any("invalid JSON" in error for error in errors))


if __name__ == "__main__":
    unittest.main()
