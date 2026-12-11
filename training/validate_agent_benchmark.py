#!/usr/bin/env python3
"""Validate the live PYZ agent smoke benchmark dataset."""
import argparse

from agent_benchmark import load_cases


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--benchmark", required=True)
    args = parser.parse_args()
    cases = load_cases(args.benchmark)
    print(f"Validated {len(cases)} PYZ agent benchmark cases.")


if __name__ == "__main__":
    main()
