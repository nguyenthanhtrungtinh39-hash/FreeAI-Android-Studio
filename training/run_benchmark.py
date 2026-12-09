#!/usr/bin/env python3
"""Generate benchmark answers for manual rubric-based evaluation."""
import argparse
import json
from pathlib import Path

import torch
from peft import PeftModel
from transformers import AutoModelForCausalLM, AutoTokenizer


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", required=True, help="Same base model used for the adapter")
    parser.add_argument("--adapter", help="Optional LoRA adapter directory; omit to test base model")
    parser.add_argument("--benchmark", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-new-tokens", type=int, default=384)
    parser.add_argument("--temperature", type=float, default=0.0)
    args = parser.parse_args()

    tokenizer = AutoTokenizer.from_pretrained(args.adapter or args.model, use_fast=True)
    if tokenizer.chat_template is None:
        raise RuntimeError("Tokenizer has no chat_template")
    dtype = torch.float16 if torch.cuda.is_available() else torch.float32
    model = AutoModelForCausalLM.from_pretrained(
        args.model, torch_dtype=dtype, device_map="auto" if torch.cuda.is_available() else None
    )
    if args.adapter:
        model = PeftModel.from_pretrained(model, args.adapter)
    model.eval()

    rows = [json.loads(line) for line in args.benchmark.read_text(encoding="utf-8").splitlines() if line.strip()]
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8") as handle:
        for row in rows:
            messages = [{"role": "user", "content": row["prompt"]}]
            prompt = tokenizer.apply_chat_template(
                messages, tokenize=False, add_generation_prompt=True
            )
            inputs = tokenizer(prompt, return_tensors="pt")
            device = next(model.parameters()).device
            inputs = {key: value.to(device) for key, value in inputs.items()}
            generation = {"max_new_tokens": args.max_new_tokens, "do_sample": args.temperature > 0}
            if args.temperature > 0:
                generation["temperature"] = args.temperature
                generation["top_p"] = 0.9
            with torch.inference_mode():
                output = model.generate(**inputs, **generation)
            answer_tokens = output[0][inputs["input_ids"].shape[1]:]
            answer = tokenizer.decode(answer_tokens, skip_special_tokens=True).strip()
            result = {
                "id": row["id"],
                "category": row.get("category", "uncategorized"),
                "prompt": row["prompt"],
                "rubric": row.get("rubric", []),
                "answer": answer,
                "automatic_score": None,
                "evaluation_note": "Manual rubric scoring required; this output is not a verified capability score.",
            }
            handle.write(json.dumps(result, ensure_ascii=False) + "\n")
            print(f"Generated: {row['id']}")
    print(f"Results written to: {args.output}")


if __name__ == "__main__":
    main()
