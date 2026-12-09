#!/usr/bin/env python3
"""Validate chat-style JSONL before a PYZ fine-tuning run."""
import argparse
import json
import sys
from pathlib import Path

ALLOWED_ROLES = {"system", "user", "assistant"}


def load_jsonl(path: Path):
    records = []
    errors = []
    if not path.is_file():
        return records, [f"{path}: file does not exist"]
    for line_no, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if not raw.strip():
            continue
        try:
            item = json.loads(raw)
        except json.JSONDecodeError as exc:
            errors.append(f"{path}:{line_no}: invalid JSON: {exc}")
            continue
        if not isinstance(item, dict):
            errors.append(f"{path}:{line_no}: expected a JSON object")
            continue
        messages = item.get("messages")
        if not isinstance(messages, list):
            errors.append(f"{path}:{line_no}: expected an object with a messages array")
            continue
        if len(messages) < 2:
            errors.append(f"{path}:{line_no}: at least two messages are required")
            continue

        valid = True
        normalized_roles = []
        for index, message in enumerate(messages):
            if not isinstance(message, dict):
                errors.append(f"{path}:{line_no}: message {index} must be an object")
                valid = False
                continue
            role = message.get("role")
            content = message.get("content")
            normalized_roles.append(role)
            if role not in ALLOWED_ROLES:
                errors.append(f"{path}:{line_no}: unsupported role at message {index}: {role!r}")
                valid = False
            if not isinstance(content, str) or not content.strip():
                errors.append(f"{path}:{line_no}: message {index} has empty/non-text content")
                valid = False

        if not any(role == "user" for role in normalized_roles):
            errors.append(f"{path}:{line_no}: at least one user message is required")
            valid = False
        if not isinstance(messages[-1], dict) or messages[-1].get("role") != "assistant":
            errors.append(f"{path}:{line_no}: final message must be from assistant")
            valid = False
        if valid:
            records.append(item)
    return records, errors


def fingerprints(items):
    return {
        json.dumps(item["messages"], ensure_ascii=False, sort_keys=True)
        for item in items
    }


def validate_datasets(train_path: Path, validation_path: Path):
    train, train_errors = load_jsonl(train_path)
    validation, validation_errors = load_jsonl(validation_path)
    errors = train_errors + validation_errors

    if not train:
        errors.append(f"{train_path}: training dataset contains no valid records")
    if not validation:
        errors.append(f"{validation_path}: validation dataset contains no valid records")

    overlap = fingerprints(train) & fingerprints(validation)
    if overlap:
        errors.append(f"train/validation leakage: {len(overlap)} identical conversation(s)")
    return train, validation, errors


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--train", required=True, type=Path)
    parser.add_argument("--validation", required=True, type=Path)
    args = parser.parse_args()

    train, validation, errors = validate_datasets(args.train, args.validation)
    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        print("Dataset validation FAILED.")
        return 1

    print(f"Dataset validation OK: train={len(train)}, validation={len(validation)}")
    print("Note: schema validation does not verify factual correctness, provenance, licensing, or benchmark quality.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
