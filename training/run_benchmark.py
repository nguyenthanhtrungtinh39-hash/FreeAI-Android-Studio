#!/usr/bin/env python3
"""Generate reproducible benchmark answers with latency and runtime metadata."""
import argparse
import hashlib
import json
import platform
import time
from datetime import datetime, timezone
from pathlib import Path

import torch
from peft import PeftModel
from transformers import AutoModelForCausalLM, AutoTokenizer
from validate_benchmark import load_jsonl


def sha256_file(path: Path):
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", required=True, help="Hugging Face model ID or local directory")
    parser.add_argument("--adapter", help="Optional LoRA adapter directory; omit to test base model")
    parser.add_argument("--benchmark", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-new-tokens", type=int, default=384)
    parser.add_argument("--max-input-tokens", type=int, default=8192)
    parser.add_argument("--revision", help="Optional immutable model revision/commit")
    parser.add_argument("--temperature", type=float, default=0.0)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    if not 1 <= args.max_new_tokens <= 4096:
        parser.error("max-new-tokens must be between 1 and 4096")
    if not 128 <= args.max_input_tokens <= 32768:
        parser.error("max-input-tokens must be between 128 and 32768")
    if not 0.0 <= args.temperature <= 2.0:
        parser.error("temperature must be between 0 and 2")

    rows, benchmark_errors = load_jsonl(args.benchmark)
    if benchmark_errors:
        parser.error("benchmark validation failed: " + "; ".join(benchmark_errors))

    torch.manual_seed(args.seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(args.seed)

    tokenizer_options = {"use_fast": True}
    if not args.adapter and args.revision:
        tokenizer_options["revision"] = args.revision
    tokenizer = AutoTokenizer.from_pretrained(
        args.adapter or args.model, **tokenizer_options
    )
    if tokenizer.chat_template is None:
        raise RuntimeError("Tokenizer has no chat_template")
    dtype = torch.float16 if torch.cuda.is_available() else torch.float32
    model = AutoModelForCausalLM.from_pretrained(
        args.model, torch_dtype=dtype,
        device_map="auto" if torch.cuda.is_available() else None,
        **({"revision": args.revision} if args.revision else {}),
    )
    if args.adapter:
        model = PeftModel.from_pretrained(model, args.adapter)
    model.eval()
    context_limit = getattr(model.config, "max_position_embeddings", None)
    if context_limit is None:
        context_limit = getattr(model.config, "n_positions", None)
    try:
        context_limit = int(context_limit)
        if context_limit <= 0 or context_limit >= 1_000_000:
            context_limit = None
    except (TypeError, ValueError):
        context_limit = None
    if context_limit is not None and args.max_new_tokens >= context_limit:
        parser.error(
            f"max-new-tokens ({args.max_new_tokens}) must be smaller than "
            f"the model context window ({context_limit})"
        )

    if torch.cuda.is_available():
        torch.cuda.reset_peak_memory_stats()

    args.output.parent.mkdir(parents=True, exist_ok=True)
    measurements = []
    with args.output.open("w", encoding="utf-8") as handle:
        for row in rows:
            messages = [{"role": "user", "content": row["prompt"]}]
            prompt = tokenizer.apply_chat_template(
                messages, tokenize=False, add_generation_prompt=True
            )
            inputs = tokenizer(
                prompt, return_tensors="pt", add_special_tokens=False
            )
            prompt_token_count = int(inputs["input_ids"].shape[1])
            allowed_input = min(
                args.max_input_tokens,
                context_limit - args.max_new_tokens if context_limit else args.max_input_tokens,
            )
            if prompt_token_count > allowed_input:
                raise ValueError(
                    f"Task {row['id']} has {prompt_token_count} prompt tokens; "
                    f"allowed input limit is {allowed_input}. Shorten the task or use a larger context model."
                )
            embedding_layer = model.get_input_embeddings()
            device = embedding_layer.weight.device if embedding_layer is not None else next(model.parameters()).device
            if getattr(device, "type", None) == "meta":
                raise RuntimeError("Model input embeddings are not materialized")
            inputs = {key: value.to(device) for key, value in inputs.items()}
            generation = {
                "max_new_tokens": args.max_new_tokens,
                "do_sample": args.temperature > 0,
                "use_cache": True,
            }
            if tokenizer.eos_token_id is not None:
                generation["eos_token_id"] = tokenizer.eos_token_id
                generation["pad_token_id"] = (
                    tokenizer.pad_token_id
                    if tokenizer.pad_token_id is not None
                    else tokenizer.eos_token_id
                )
            if args.temperature > 0:
                generation["temperature"] = args.temperature
                generation["top_p"] = 0.9

            if torch.cuda.is_available():
                torch.cuda.synchronize()
            started = time.perf_counter()
            with torch.inference_mode():
                output = model.generate(**inputs, **generation)
            if torch.cuda.is_available():
                torch.cuda.synchronize()
            elapsed = max(time.perf_counter() - started, 1e-9)

            answer_tokens = output[0][inputs["input_ids"].shape[1]:]
            answer = tokenizer.decode(answer_tokens, skip_special_tokens=True).strip()
            completion_token_count = int(answer_tokens.shape[0])
            speed = completion_token_count / elapsed
            result = {
                "id": row["id"],
                "category": row.get("category", "uncategorized"),
                "prompt": row["prompt"],
                "rubric": row["rubric"],
                "answer": answer,
                "scores": None,
                "metrics": {
                    "prompt_tokens": prompt_token_count,
                    "completion_tokens": completion_token_count,
                    "generation_seconds": round(elapsed, 4),
                    "completion_tokens_per_second": round(speed, 3),
                },
                "evaluation_note": "Add a manual 0/1 scores array matching rubric order; timing is measured, quality is not automatically scored.",
            }
            handle.write(json.dumps(result, ensure_ascii=False) + "\n")
            measurements.append({
                "id": row["id"],
                "prompt_tokens": prompt_token_count,
                "completion_tokens": completion_token_count,
                "generation_seconds": elapsed,
                "completion_tokens_per_second": speed,
            })
            print(f"Generated: {row['id']} ({speed:.2f} tokens/s)")

    device_name = torch.cuda.get_device_name(0) if torch.cuda.is_available() else platform.processor() or "CPU"
    metadata = {
        "created_at_utc": datetime.now(timezone.utc).isoformat(),
        "base_model": args.model,
        "model_revision": args.revision,
        "adapter": args.adapter,
        "benchmark_path": str(args.benchmark),
        "benchmark_sha256": sha256_file(args.benchmark),
        "output_path": str(args.output),
        "seed": args.seed,
        "temperature": args.temperature,
        "max_new_tokens": args.max_new_tokens,
        "max_input_tokens": args.max_input_tokens,
        "model_context_limit": context_limit,
        "peak_cuda_memory_bytes": (
            int(torch.cuda.max_memory_allocated()) if torch.cuda.is_available() else None
        ),
        "torch_version": str(torch.__version__),
        "transformers_version": __import__("transformers").__version__,
        "python_version": platform.python_version(),
        "platform": platform.platform(),
        "device": device_name,
        "device_type": "cuda" if torch.cuda.is_available() else "cpu",
        "task_count": len(rows),
        "measurements": measurements,
        "quality_scoring": "manual rubric scoring; no automatic capability score",
    }
    metadata_path = args.output.with_suffix(args.output.suffix + ".metadata.json")
    metadata_path.write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Results written to: {args.output}")
    print(f"Run metadata written to: {metadata_path}")


if __name__ == "__main__":
    main()
