import json
import tempfile
import unittest
from pathlib import Path

from score_benchmark import compare, load_scored_results, summarize


class BenchmarkScoringTests(unittest.TestCase):
    def row(self, task_id, scores, category="coding"):
        return {
            "id": task_id,
            "category": category,
            "rubric": ["Criterion one", "Criterion two"],
            "scores": scores,
        }

    def write_rows(self, directory, name, rows):
        path = Path(directory) / name
        path.write_text(
            "".join(json.dumps(row) + "\n" for row in rows),
            encoding="utf-8",
        )
        return path

    def test_summary_reports_overall_and_category_scores(self):
        report = summarize([
            self.row("a", [1, 0], "coding"),
            self.row("b", [1, 1], "android"),
        ])
        self.assertEqual(report["tasks"], 2)
        self.assertEqual(report["earned_points"], 3)
        self.assertEqual(report["possible_points"], 4)
        self.assertEqual(report["score_percent"], 75.0)
        self.assertEqual(report["categories"]["coding"]["score_percent"], 50.0)

    def test_paired_comparison_reports_percentage_point_delta(self):
        baseline = [self.row("a", [1, 0]), self.row("b", [0, 0])]
        candidate = [self.row("a", [1, 1]), self.row("b", [1, 0])]
        report = compare(baseline, candidate)
        self.assertEqual(report["baseline"]["score_percent"], 25.0)
        self.assertEqual(report["candidate"]["score_percent"], 75.0)
        self.assertEqual(report["delta_percentage_points"], 50.0)

    def test_comparison_rejects_different_task_sets(self):
        with self.assertRaisesRegex(ValueError, "same task IDs"):
            compare([self.row("a", [1, 0])], [self.row("b", [1, 0])])

    def test_comparison_rejects_rubric_mismatch(self):
        baseline = [self.row("a", [1, 0])]
        candidate = [dict(self.row("a", [1, 0]), rubric=["Changed", "Criterion two"])]
        with self.assertRaisesRegex(ValueError, "Rubric mismatch"):
            compare(baseline, candidate)

    def test_invalid_scores_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            path = self.write_rows(directory, "scores.jsonl", [self.row("a", [1, 2])])
            rows, errors = load_scored_results(path)
            self.assertEqual(rows, [])
            self.assertTrue(any("integer 0 or 1" in error for error in errors))

    def test_score_count_must_match_rubric(self):
        with tempfile.TemporaryDirectory() as directory:
            path = self.write_rows(directory, "scores.jsonl", [self.row("a", [1])])
            rows, errors = load_scored_results(path)
            self.assertEqual(rows, [])
            self.assertTrue(any("match rubric length" in error for error in errors))

    def test_duplicate_task_ids_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            path = self.write_rows(directory, "scores.jsonl", [
                self.row("a", [1, 0]),
                self.row("a", [1, 1]),
            ])
            rows, errors = load_scored_results(path)
            self.assertEqual(len(rows), 1)
            self.assertTrue(any("duplicate task id" in error for error in errors))


if __name__ == "__main__":
    unittest.main()
