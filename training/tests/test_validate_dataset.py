import json
import tempfile
import unittest
from pathlib import Path

from validate_dataset import load_jsonl, validate_datasets


class DatasetValidatorTests(unittest.TestCase):
    def write_jsonl(self, directory, name, rows):
        path = Path(directory) / name
        path.write_text(
            "".join(json.dumps(row, ensure_ascii=False) + "\n" for row in rows),
            encoding="utf-8",
        )
        return path

    def valid_record(self, prompt):
        return {"messages": [
            {"role": "user", "content": prompt},
            {"role": "assistant", "content": "A valid answer."},
        ]}

    def test_valid_train_and_validation_pass(self):
        with tempfile.TemporaryDirectory() as directory:
            train = self.write_jsonl(directory, "train.jsonl", [self.valid_record("train")])
            validation = self.write_jsonl(
                directory, "validation.jsonl", [self.valid_record("validation")]
            )
            train_rows, validation_rows, errors = validate_datasets(train, validation)
            self.assertEqual(len(train_rows), 1)
            self.assertEqual(len(validation_rows), 1)
            self.assertEqual(errors, [])

    def test_non_object_final_message_returns_validation_error_not_crash(self):
        with tempfile.TemporaryDirectory() as directory:
            path = self.write_jsonl(directory, "bad.jsonl", [{
                "messages": [
                    {"role": "user", "content": "Question"},
                    "not-an-object",
                ]
            }])
            rows, errors = load_jsonl(path)
            self.assertEqual(rows, [])
            self.assertTrue(any("message 1 must be an object" in error for error in errors))
            self.assertTrue(any("final message must be from assistant" in error for error in errors))

    def test_empty_datasets_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            train = self.write_jsonl(directory, "train.jsonl", [])
            validation = self.write_jsonl(
                directory, "validation.jsonl", [self.valid_record("validation")]
            )
            _, _, errors = validate_datasets(train, validation)
            self.assertTrue(any("training dataset contains no valid records" in e for e in errors))

    def test_train_validation_leakage_is_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            record = self.valid_record("same prompt")
            train = self.write_jsonl(directory, "train.jsonl", [record])
            validation = self.write_jsonl(directory, "validation.jsonl", [record])
            _, _, errors = validate_datasets(train, validation)
            self.assertTrue(any("train/validation leakage" in error for error in errors))

    def test_missing_user_message_is_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            path = self.write_jsonl(directory, "bad.jsonl", [{
                "messages": [
                    {"role": "system", "content": "System"},
                    {"role": "assistant", "content": "Answer"},
                ]
            }])
            rows, errors = load_jsonl(path)
            self.assertEqual(rows, [])
            self.assertTrue(any("at least one user message" in error for error in errors))

    def test_unknown_role_and_blank_content_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            path = self.write_jsonl(directory, "bad.jsonl", [{
                "messages": [
                    {"role": "user", "content": "Question"},
                    {"role": "tool", "content": " "},
                    {"role": "assistant", "content": "Answer"},
                ]
            }])
            rows, errors = load_jsonl(path)
            self.assertEqual(rows, [])
            self.assertTrue(any("unsupported role" in error for error in errors))
            self.assertTrue(any("empty/non-text content" in error for error in errors))


if __name__ == "__main__":
    unittest.main()
