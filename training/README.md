# PYZ Training Lab (v1)

This folder contains a reproducible, API-key-optional supervised fine-tuning (SFT) and evaluation workflow for PYZ's general reasoning and software-engineering scope. It does not contain safety-policy training material; that work is owned separately by the collaborator designated by the project owner.

## What this is — and is not

- It fine-tunes an existing, locally accessible or public Hugging Face causal language model using LoRA adapters.
- It does **not** train a foundation model from scratch or create new base-model weights.
- It does not call paid model APIs. Public model downloads normally need no API key; gated repositories may require their own access approval.
- The Android app does not train the model. Training needs a compatible computer/GPU environment. A phone is suitable for inference with small models, not practical large-scale training.
- Never describe an adapter as an independently trained PYZ foundation model.

## Scope and data quality

The starter SFT dataset is intentionally small and experimental. It covers programming, debugging, Android/Gradle, algorithms, math, logic, technical explanation, and problem decomposition. It is not sufficient to establish broad model capability or parity with commercial assistants. Add only data with documented provenance and compatible licenses; exclude secrets, personal data, copyrighted dumps, and unverified answers.

The held-out benchmark currently contains 30 authored tasks across algorithms, debugging, Android, Kotlin, backend, security engineering, concurrency, testing, reliability, multi-agent synthesis, and retrieval. It is a smoke-test/evaluation starter, not a statistically representative benchmark. Its rubric is human-scored; generated answers do not receive an automatic capability score.

## Setup

Python 3.10+ recommended. Create a virtual environment, then:

```bash
python -m venv .venv
source .venv/bin/activate
pip install -r training/requirements.txt
```

Install a PyTorch build appropriate for the training machine before installing the remaining packages if the default package does not match its CUDA/ROCm hardware.

## Validate data

From repository root:

```bash
python training/validate_dataset.py --train training/data/train.jsonl --validation training/data/validation.jsonl
python training/validate_benchmark.py --benchmark training/data/benchmark.jsonl
```

The benchmark validator checks JSONL syntax, unique IDs/prompts, categories, and non-empty rubric criteria. These checks do not verify factual correctness, data provenance, licensing, or rubric fairness.

## Train a LoRA adapter

Choose a base model whose license and hardware requirements you have checked. For the first substantial PYZ adapter experiment, use the Qwen3 8B Base checkpoint with QLoRA (4-bit NF4) on a compatible CUDA GPU:

```bash
python training/train_lora.py \
  --model Qwen/Qwen2.5-Coder-1.5B-Instruct \
  --train training/data/train.jsonl \
  --validation training/data/validation.jsonl \
  --output runs/pyz-coder-lora-v1 \
  --epochs 2 \
  --max-length 2048 \
  --seed 42
```

For reproducible base-model loading, add `--revision` with an immutable Hugging Face commit SHA. The runner records the base revision, seed, package versions, device, dataset hashes, and LoRA configuration in `training-metadata.json`.
```

Qwen3-8B-Base is an 8.2B-parameter pretrained causal LM under Apache-2.0. QLoRA 4-bit reduces training memory but still requires a compatible CUDA GPU; it does not make training free or guarantee that a free Colab GPU will be available. The checked-in 12/3 dataset is only a pipeline smoke test, not enough to create a capable assistant. Verify the exact model card/license and hardware before a real run.

## Evaluate

```bash
python training/run_benchmark.py \
  --model Qwen/Qwen2.5-Coder-1.5B-Instruct \
  --adapter runs/pyz-coder-lora-v1 \
  --benchmark training/data/benchmark.jsonl \
  --output runs/pyz-coder-lora-v1/benchmark-results.jsonl \
  --max-input-tokens 8192 \
  --max-new-tokens 384
```

For reproducibility, pass `--revision` with an immutable model commit when available. The runner rejects prompts that exceed the configured input budget or the model context window, places inputs on the model's input-embedding device (important for automatic device maps), and records context and peak CUDA-memory metadata.

Compare base and adapter using the same prompts, decoding settings, hardware, and evaluator. Score each rubric criterion manually as 1 (met) or 0 (not met), preferably with blind review, by adding a `scores` array to each output JSONL record in the same order as its `rubric` array. Then aggregate or compare paired runs:

```bash
python training/score_benchmark.py --results runs/pyz-coder-lora-v1/benchmark-results-scored.jsonl --output runs/pyz-coder-lora-v1/score-report.json
python training/score_benchmark.py --baseline runs/base/benchmark-results-scored.jsonl --results runs/pyz-coder-lora-v1/benchmark-results-scored.jsonl --output runs/pyz-coder-lora-v1/paired-comparison.json
```

The comparison requires exactly the same task IDs and rubric wording. Its delta is a human rubric score difference, not a general intelligence or Claude/GPT parity score. Record model and adapter revisions, dataset hashes, hardware, package versions, evaluator protocol, and settings. Do not publish a score until the full evaluation procedure and results are reproducible.

## Evaluate agent tool selection

This is a separate live smoke test for the experimental `/v1/agent/completions` loop. It measures whether the configured model selects the registered calculator/unit-converter tools when appropriate, avoids tools for simple chat, executes selected tools successfully, and includes expected answer fragments. It is only an 8-case starter set, not a reasoning benchmark or proof of model quality.

Start the PYZ server with a real `MODEL_ID` and bearer token, then from the repository root:

```bash
python training/validate_agent_benchmark.py --benchmark training/agent_benchmark.jsonl
export PYZ_BEARER_TOKEN="your-server-token"
export PYZ_AGENT_ENDPOINT="http://127.0.0.1:8000/v1/agent/completions"
python training/run_agent_benchmark.py \
  --benchmark training/agent_benchmark.jsonl \
  --output runs/agent-benchmark-results.json
```

The runner uses only the server bearer token; it does not require a paid model API key. It records tool-choice accuracy, execution accuracy, answer-match rate, and per-case traces. It returns a non-zero exit code if any case fails. CI validates the dataset and scorer but does not call a live model; real results must be run and reviewed against the actual model/runtime being evaluated.

## Promotion gates

1. Validate dataset syntax and review provenance/licensing.
2. Freeze a dataset version and record its SHA-256.
3. Run a training smoke test, then full training on suitable hardware.
4. Preserve base model, adapter, tokenizer, arguments, package versions, and logs.
5. Run held-out benchmark and regression checks against the base model.
6. Promote only if measured results improve without unacceptable regressions.
7. Export/convert separately and test compatibility with the intended inference runtime.

No actual PYZ fine-tuning has been completed yet. CI validates source and dataset structure; it does not train weights or prove model quality.


## Google Colab notebook

A ready-to-run Colab notebook for the first GPU smoke test is available here:

- [Open PYZ LoRA notebook in Google Colab](https://colab.research.google.com/github/nguyenthanhtrungtinh39-hash/FreeAI-Android-Studio/blob/feature/pyz-tool-runtime-v1/training/colab/PYZ_LoRA_Colab.ipynb)
- [Notebook instructions](colab/README.md)

The notebook checks GPU availability, validates the checked-in datasets, runs a small LoRA experiment, generates benchmark outputs, and optionally copies results to the user's Google Drive. It does not push files to GitHub or request a GitHub token. The starter dataset is only a smoke-test fixture, not enough to establish meaningful model capability.
