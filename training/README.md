# PYZ Training Lab (v1)

This folder adds a reproducible, API-key-optional supervised fine-tuning (SFT) pipeline for PYZ's **general reasoning and software-engineering scope**. It does not contain safety-policy training material; that work is owned separately by the collaborator designated by the project owner.

## What this is — and is not

- It fine-tunes an existing, locally accessible or public Hugging Face causal language model using LoRA adapters.
- It does **not** train a foundation model from scratch and does not create new base-model weights.
- It does not call paid model APIs. Public model downloads normally need no API key; gated repositories may require their own access approval.
- The Android app does not train the model. Training needs a compatible computer/GPU environment. A phone is suitable for inference with small quantized models, not practical large-scale training.
- Never describe an adapter as an independently trained PYZ foundation model.

## Scope

The starter dataset covers programming, debugging, Android/Gradle, algorithms, math, logic, technical explanation, and problem decomposition. Examples teach concise explanations and verifiable solutions, not private hidden chain-of-thought. Add only data you have rights to use; remove secrets, personal data, copyrighted dumps, and unverified answers.

## Setup

Python 3.10+ recommended. Create a virtual environment, then:

```bash
python -m venv .venv
# Linux/macOS
source .venv/bin/activate
# Windows PowerShell: .venv\Scripts\Activate.ps1
pip install -r training/requirements.txt
```

Install a PyTorch build appropriate for the training machine from the official PyTorch selector before installing the remaining packages if the default package does not match its CUDA/ROCm hardware.

## Validate data

From repository root:

```bash
python training/validate_dataset.py --train training/data/train.jsonl --validation training/data/validation.jsonl
```

Each line is one JSON object with a `messages` array. Allowed roles are `system`, `user`, and `assistant`; each message has non-empty `content`. Every record must end with an assistant message. Keep one conversation per line.

## Train a LoRA adapter

Choose a base model whose license and hardware requirements you have checked. For a small public model:

```bash
python training/train_lora.py \
  --model Qwen/Qwen2.5-Coder-1.5B-Instruct \
  --train training/data/train.jsonl \
  --validation training/data/validation.jsonl \
  --output runs/pyz-coder-lora-v1 \
  --epochs 2 \
  --max-length 2048
```

The model name above is an example, not a claim that it is the best model or that it has been downloaded. Use a local model directory instead if internet access is unavailable. The script saves an adapter and tokenizer; it does not overwrite the base model. Training cost and feasible batch size depend on GPU memory. Start with a small batch and verify a short run before scaling.

## Evaluate

```bash
python training/run_benchmark.py \
  --model Qwen/Qwen2.5-Coder-1.5B-Instruct \
  --adapter runs/pyz-coder-lora-v1 \
  --benchmark training/data/benchmark.jsonl \
  --output runs/pyz-coder-lora-v1/benchmark-results.jsonl
```

Benchmark outputs are **model responses**, not an automatic proof of quality. Review them against each task's rubric. Compare base and adapter using the same prompts, decoding settings, hardware, and evaluator. Do not publish a score until the complete evaluation set and scoring procedure are documented.

## Versioning and promotion gates

1. Validate dataset syntax and review provenance/licensing.
2. Freeze a dataset version and record its SHA-256.
3. Run a short training smoke test, then full training.
4. Keep the base model, adapter, tokenizer, training arguments, package versions, and logs together.
5. Run held-out benchmark and regression checks against the base model.
6. Promote only if measured results improve without unacceptable regressions.
7. Export/convert to GGUF separately and test with the Android runtime; adapter training does not automatically create a compatible GGUF.

## Data format example

```json
{"messages":[{"role":"user","content":"Explain why this loop is O(n)."},{"role":"assistant","content":"It visits each of the n elements once, doing constant work per element, so the total work grows linearly: O(n)."}]}
```

Do not put credentials, private user chats, or hidden reasoning traces in the dataset.
