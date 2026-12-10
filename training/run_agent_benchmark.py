#!/usr/bin/env python3
"""Run live tool-selection smoke cases against a configured PYZ agent endpoint."""
import argparse
import json
import os
import sys
import urllib.error
import urllib.request
from pathlib import Path

from agent_benchmark import load_cases, score_case, summarize


def call_agent(endpoint, token, model, case, timeout):
    payload = {
        "model": model,
        "messages": case["messages"],
        "max_tool_calls": case["max_tool_calls"],
    }
    request = urllib.request.Request(
        endpoint,
        data=json.dumps(payload).encode("utf-8"),
        headers={
            "Authorization": f"Bearer {token}",
            "Content-Type": "application/json",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return json.loads(response.read().decode("utf-8")), None
    except urllib.error.HTTPError as exc:
        return {}, f"HTTP {exc.code}"
    except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as exc:
        return {}, type(exc).__name__


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--endpoint",
        default=os.environ.get(
            "PYZ_AGENT_ENDPOINT",
            "http://127.0.0.1:8000/v1/agent/completions",
        ),
    )
    parser.add_argument("--token", default=os.environ.get("PYZ_BEARER_TOKEN", ""))
    parser.add_argument("--model", default=os.environ.get("MODEL_ID", "pyz"))
    parser.add_argument(
        "--benchmark",
        default=str(Path(__file__).with_name("agent_benchmark.jsonl")),
    )
    parser.add_argument("--output", default="agent-benchmark-results.json")
    parser.add_argument("--timeout", type=float, default=180.0)
    args = parser.parse_args()

    if not args.token:
        parser.error("set --token or PYZ_BEARER_TOKEN; no model API key is used")
    if not args.endpoint.startswith(("http://", "https://")):
        parser.error("endpoint must use HTTP or HTTPS")
    if args.timeout <= 0:
        parser.error("timeout must be positive")

    cases = load_cases(args.benchmark)
    results = []
    for case in cases:
        response, error = call_agent(
            args.endpoint, args.token, args.model, case, args.timeout
        )
        if error:
            result = {
                "id": case["id"],
                "passed": False,
                "tool_choice_correct": False,
                "tool_execution_ok": False,
                "answer_matches": False,
                "answer": "",
                "tool_trace": [],
                "request_error": error,
            }
        else:
            result = score_case(case, response)
        results.append(result)
        state = "PASS" if result["passed"] else "FAIL"
        print(f"{state} {case['id']}")

    report = {
        "endpoint": args.endpoint,
        "model": args.model,
        "summary": summarize(results),
        "results": results,
    }
    output_path = Path(args.output)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(json.dumps(report["summary"], ensure_ascii=False, indent=2))
    return 0 if report["summary"]["failed"] == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
