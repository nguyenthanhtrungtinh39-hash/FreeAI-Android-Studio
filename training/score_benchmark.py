#!/usr/bin/env python3
"""Aggregate human rubric scores and compare two PYZ benchmark runs."""
import argparse
import json
import sys
from collections import defaultdict
from pathlib import Path


def load_scored_results(path: Path):
    rows = []
    errors = []
    if not path.is_file():
        return rows, [f"{path}: file does not exist"]
    seen = set()
    for line_number, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if not raw.strip():
            continue
        try:
            row = json.loads(raw)
        except json.JSONDecodeError as exc:
            errors.append(f"{path}:{line_number}: invalid JSON: {exc}")
            continue
        if not isinstance(row, dict):
            errors.append(f"{path}:{line_number}: expected an object")
            continue
        task_id = row.get("id")
        rubric = row.get("rubric")
        scores = row.get("scores")
        if not isinstance(task_id, str) or not task_id.strip():
            errors.append(f"{path}:{line_number}: id must be a non-empty string")
            continue
        task_id = task_id.strip()
        if task_id in seen:
            errors.append(f"{path}:{line_number}: duplicate task id {task_id!r}")
            continue
        seen.add(task_id)
        if not isinstance(rubric, list) or not rubric:
            errors.append(f"{path}:{line_number}: rubric must be a non-empty list")
            continue
        if not isinstance(scores, list) or len(scores) != len(rubric):
            errors.append(f"{path}:{line_number}: scores must match rubric length")
            continue
        if any(type(score) is not int or score not in (0, 1) for score in scores):
            errors.append(f"{path}:{line_number}: every score must be integer 0 or 1")
            continue
        if any(not isinstance(item, str) or not item.strip() for item in rubric):
            errors.append(f"{path}:{line_number}: rubric entries must be non-empty strings")
            continue
        rows.append({
            "id": task_id,
            "category": row.get("category", "uncategorized"),
            "rubric": rubric,
            "scores": scores,
        })
    if not rows:
        errors.append(f"{path}: no valid scored results found")
    return rows, errors


def summarize(rows):
    total_points = sum(sum(row["scores"]) for row in rows)
    total_possible = sum(len(row["scores"]) for row in rows)
    categories = defaultdict(lambda: {"earned": 0, "possible": 0, "tasks": 0})
    for row in rows:
        category = row["category"] if isinstance(row["category"], str) and row["category"].strip() else "uncategorized"
        categories[category]["earned"] += sum(row["scores"])
        categories[category]["possible"] += len(row["scores"])
        categories[category]["tasks"] += 1
    return {
        "tasks": len(rows),
        "earned_points": total_points,
        "possible_points": total_possible,
        "score_percent": round(100 * total_points / total_possible, 2) if total_possible else 0.0,
        "categories": {
            name: {
                **values,
                "score_percent": round(100 * values["earned"] / values["possible"], 2)
                if values["possible"] else 0.0,
            }
            for name, values in sorted(categories.items())
        },
    }


def compare(baseline, candidate):
    baseline_by_id = {row["id"]: row for row in baseline}
    candidate_by_id = {row["id"]: row for row in candidate}
    if baseline_by_id.keys() != candidate_by_id.keys():
        raise ValueError("Baseline and candidate must contain exactly the same task IDs")
    for task_id in baseline_by_id:
        if baseline_by_id[task_id]["rubric"] != candidate_by_id[task_id]["rubric"]:
            raise ValueError(f"Rubric mismatch for task {task_id}")
        if len(baseline_by_id[task_id]["scores"]) != len(candidate_by_id[task_id]["scores"]):
            raise ValueError(f"Score length mismatch for task {task_id}")
    baseline_summary = summarize(baseline)
    candidate_summary = summarize(candidate)
    return {
        "baseline": baseline_summary,
        "candidate": candidate_summary,
        "delta_percentage_points": round(
            candidate_summary["score_percent"] - baseline_summary["score_percent"], 2
        ),
        "interpretation": "Human rubric score difference only; not a general intelligence or parity claim.",
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--results", required=True, type=Path, help="Candidate results with manual scores")
    parser.add_argument("--baseline", type=Path, help="Optional baseline results with the same task IDs and rubrics")
    parser.add_argument("--output", type=Path, help="Optional JSON report output path")
    args = parser.parse_args()

    candidate, errors = load_scored_results(args.results)
    baseline = None
    if args.baseline:
        baseline, baseline_errors = load_scored_results(args.baseline)
        errors.extend(baseline_errors)
    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        return 1

    try:
        report = compare(baseline, candidate) if baseline is not None else summarize(candidate)
    except ValueError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1
    rendered = json.dumps(report, ensure_ascii=False, indent=2)
    print(rendered)
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(rendered + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
