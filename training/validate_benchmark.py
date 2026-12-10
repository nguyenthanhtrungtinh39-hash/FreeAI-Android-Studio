#!/usr/bin/env python3
"""Validate PYZ benchmark tasks before spending time or compute on evaluation."""
import argparse
import json
import sys
from pathlib import Path


def validate_rows(rows):
    errors = []
    if not isinstance(rows, list) or not rows:
        return ["benchmark must contain at least one task"]
    seen_ids = set()
    seen_prompts = set()
    for index, row in enumerate(rows, 1):
        prefix = f"task {index}"
        if not isinstance(row, dict):
            errors.append(f"{prefix}: expected an object")
            continue
        task_id = row.get("id")
        prompt = row.get("prompt")
        category = row.get("category")
        rubric = row.get("rubric")
        if not isinstance(task_id, str) or not task_id.strip():
            errors.append(f"{prefix}: id must be a non-empty string")
        else:
            task_id = task_id.strip()
            if not task_id:
                errors.append(f"{prefix}: id must be a non-empty string")
            elif task_id in seen_ids:
                errors.append(f"{prefix}: duplicate id {task_id!r}")
            else:
                seen_ids.add(task_id)
        if not isinstance(prompt, str) or len(prompt.strip()) < 12:
            errors.append(f"{prefix}: prompt must contain at least 12 non-whitespace characters")
        elif prompt.strip() in seen_prompts:
            errors.append(f"{prefix}: duplicate prompt")
        else:
            seen_prompts.add(prompt.strip())
        if not isinstance(category, str) or not category.strip():
            errors.append(f"{prefix}: category must be a non-empty string")
        if not isinstance(rubric, list) or not rubric:
            errors.append(f"{prefix}: rubric must be a non-empty list")
        elif any(not isinstance(item, str) or not item.strip() for item in rubric):
            errors.append(f"{prefix}: every rubric item must be a non-empty string")
    return errors


def load_jsonl(path):
    rows = []
    errors = []
    if not path.is_file():
        return rows, [f"{path}: file does not exist"]
    for line_number, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if not raw.strip():
            continue
        try:
            rows.append(json.loads(raw))
        except json.JSONDecodeError as exc:
            errors.append(f"{path}:{line_number}: invalid JSON: {exc}")
    if not errors:
        errors.extend(validate_rows(rows))
    return rows, errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--benchmark", required=True, type=Path)
    args = parser.parse_args()
    rows, errors = load_jsonl(args.benchmark)
    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        print("Benchmark validation FAILED.")
        return 1
    categories = sorted({row["category"] for row in rows})
    print(f"Benchmark validation OK: {len(rows)} tasks across {len(categories)} categories")
    print("Categories: " + ", ".join(categories))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
