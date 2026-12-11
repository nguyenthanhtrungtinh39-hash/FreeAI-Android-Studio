#!/usr/bin/env python3
"""LoRA SFT runner for PYZ. Trains an adapter, never a foundation model."""
import argparse
import json
import hashlib
import platform
from pathlib import Path

import torch
from datasets import Dataset
from transformers import (
    AutoModelForCausalLM,
    AutoTokenizer,
    DataCollatorForSeq2Seq,
    Trainer,
    TrainingArguments,
    BitsAndBytesConfig,
    set_seed,
)
from peft import LoraConfig, TaskType, get_peft_model, prepare_model_for_kbit_training
from validate_dataset import validate_datasets


def encode_record(record, tokenizer, max_length):
    messages = record["messages"]
    if not messages or messages[-1].get("role") != "assistant":
        raise ValueError("Every training record must end with an assistant message")

    prompt_messages = messages[:-1]
    prompt_text = tokenizer.apply_chat_template(
        prompt_messages, tokenize=False, add_generation_prompt=True
    )
    full_text = tokenizer.apply_chat_template(
        messages, tokenize=False, add_generation_prompt=False
    )
    prompt_ids = tokenizer(prompt_text, add_special_tokens=False)["input_ids"]
    full = tokenizer(
        full_text,
        add_special_tokens=False,
        truncation=True,
        max_length=max_length,
    )
    input_ids = full["input_ids"]
    if input_ids[:len(prompt_ids)] != prompt_ids[:len(input_ids)]:
        raise ValueError(
            "Tokenizer chat template does not preserve the prompt as a prefix; "
            "cannot safely mask user tokens for this model template."
        )
    prompt_len = min(len(prompt_ids), len(input_ids))
    labels = list(input_ids)
    labels[:prompt_len] = [-100] * prompt_len
    if all(token == -100 for token in labels):
        raise ValueError("Assistant target was truncated; increase --max-length")
    return {"input_ids": input_ids, "attention_mask": full["attention_mask"], "labels": labels}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", required=True, help="Hugging Face model ID or local model directory")
    parser.add_argument("--revision", help="Optional immutable base-model revision/commit")
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--train", type=Path, required=True)
    parser.add_argument("--validation", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--epochs", type=float, default=2.0)
    parser.add_argument("--learning-rate", type=float, default=2e-4)
    parser.add_argument("--max-length", type=int, default=2048)
    parser.add_argument("--load-in-4bit", action="store_true", help="Use QLoRA 4-bit NF4; requires CUDA and bitsandbytes")
    parser.add_argument("--batch-size", type=int, default=1)
    parser.add_argument("--gradient-accumulation", type=int, default=8)
    parser.add_argument("--lora-r", type=int, default=16)
    parser.add_argument("--lora-alpha", type=int, default=32)
    parser.add_argument("--lora-dropout", type=float, default=0.05)
    parser.add_argument(
        "--target-modules",
        default="q_proj,k_proj,v_proj,o_proj,gate_proj,up_proj,down_proj",
        help="Comma-separated module names; adjust for the selected model architecture",
    )
    args = parser.parse_args()

    if args.max_length < 128 or args.batch_size < 1 or args.gradient_accumulation < 1:
        parser.error("max-length must be >=128 and batch/gradient accumulation must be positive")
    if args.epochs <= 0 or args.learning_rate <= 0:
        parser.error("epochs and learning-rate must be positive")
    if args.lora_r < 1 or args.lora_alpha < 1:
        parser.error("lora-r and lora-alpha must be positive")
    if not 0.0 <= args.lora_dropout < 1.0:
        parser.error("lora-dropout must be in [0, 1)")
    target_modules = [name.strip() for name in args.target_modules.split(",") if name.strip()]
    if not target_modules:
        parser.error("at least one target module is required")

    train_rows, validation_rows, data_errors = validate_datasets(args.train, args.validation)
    if data_errors:
        parser.error("dataset validation failed: " + "; ".join(data_errors))
    if args.load_in_4bit and not torch.cuda.is_available():
        parser.error("--load-in-4bit requires a CUDA GPU; CPU 4-bit training is not supported")
    set_seed(args.seed)
    model_options = {"revision": args.revision} if args.revision else {}
    tokenizer = AutoTokenizer.from_pretrained(
        args.model, use_fast=True, **model_options
    )
    if tokenizer.pad_token is None:
        if tokenizer.eos_token is None:
            raise RuntimeError("Tokenizer has neither pad_token nor eos_token")
        tokenizer.pad_token = tokenizer.eos_token
    if tokenizer.chat_template is None:
        raise RuntimeError("Selected tokenizer has no chat_template; choose an instruct/chat model.")

    train_data = Dataset.from_list(
        [encode_record(row, tokenizer, args.max_length) for row in train_rows]
    )
    validation_data = Dataset.from_list(
        [encode_record(row, tokenizer, args.max_length) for row in validation_rows]
    )

    dtype = torch.bfloat16 if torch.cuda.is_available() and torch.cuda.is_bf16_supported() else (
        torch.float16 if torch.cuda.is_available() else torch.float32
    )
    load_options = {}
    if args.load_in_4bit:
        load_options["quantization_config"] = BitsAndBytesConfig(
            load_in_4bit=True,
            bnb_4bit_quant_type="nf4",
            bnb_4bit_compute_dtype=dtype,
            bnb_4bit_use_double_quant=True,
        )
    model = AutoModelForCausalLM.from_pretrained(
        args.model,
        torch_dtype=dtype,
        device_map="auto" if torch.cuda.is_available() else None,
        **load_options,
        **model_options,
    )
    model.config.use_cache = False
    if args.load_in_4bit:
        model = prepare_model_for_kbit_training(model, use_gradient_checkpointing=True)
    else:
        model.gradient_checkpointing_enable()
        model.enable_input_require_grads()

    lora = LoraConfig(
        task_type=TaskType.CAUSAL_LM,
        r=args.lora_r,
        lora_alpha=args.lora_alpha,
        lora_dropout=args.lora_dropout,
        target_modules=target_modules,
        bias="none",
    )
    model = get_peft_model(model, lora)
    model.print_trainable_parameters()

    args.output.mkdir(parents=True, exist_ok=True)
    training_args = TrainingArguments(
        output_dir=str(args.output / "checkpoints"),
        num_train_epochs=args.epochs,
        learning_rate=args.learning_rate,
        seed=args.seed,
        data_seed=args.seed,
        per_device_train_batch_size=args.batch_size,
        per_device_eval_batch_size=args.batch_size,
        gradient_accumulation_steps=args.gradient_accumulation,
        eval_strategy="epoch",
        save_strategy="epoch",
        logging_strategy="steps",
        logging_steps=5,
        save_total_limit=2,
        load_best_model_at_end=True,
        metric_for_best_model="eval_loss",
        greater_is_better=False,
        fp16=(dtype == torch.float16),
        bf16=(dtype == torch.bfloat16),
        gradient_checkpointing=True,
        report_to="none",
        remove_unused_columns=False,
    )
    trainer = Trainer(
        model=model,
        args=training_args,
        train_dataset=train_data,
        eval_dataset=validation_data,
        data_collator=DataCollatorForSeq2Seq(
            tokenizer=tokenizer, padding=True, label_pad_token_id=-100, return_tensors="pt"
        ),
    )
    trainer.train()
    model.save_pretrained(args.output / "adapter")
    tokenizer.save_pretrained(args.output / "adapter")
    (args.output / "training-metadata.json").write_text(
        json.dumps(
            {
                "base_model": args.model,
                "base_model_revision": args.revision,
                "seed": args.seed,
                "python_version": platform.python_version(),
                "torch_version": str(torch.__version__),
                "transformers_version": __import__("transformers").__version__,
                "datasets_version": __import__("datasets").__version__,
                "peft_version": __import__("peft").__version__,
                "device_type": "cuda" if torch.cuda.is_available() else "cpu",
                "device_name": (
                    torch.cuda.get_device_name(0) if torch.cuda.is_available() else "CPU"
                ),
                "train_sha256": hashlib.sha256(args.train.read_bytes()).hexdigest(),
                "validation_sha256": hashlib.sha256(args.validation.read_bytes()).hexdigest(),
                "train_records": len(train_rows),
                "validation_records": len(validation_rows),
                "epochs": args.epochs,
                "learning_rate": args.learning_rate,
                "max_length": args.max_length,
                "batch_size": args.batch_size,
                "gradient_accumulation": args.gradient_accumulation,
                "lora_r": args.lora_r,
                "lora_alpha": args.lora_alpha,
                "lora_dropout": args.lora_dropout,
                "target_modules": args.target_modules,
                "adapter_type": "QLoRA" if args.load_in_4bit else "LoRA",
                "load_in_4bit": args.load_in_4bit,
                "foundation_model_trained_from_scratch": False,
            },
            indent=2,
        ) + "\n",
        encoding="utf-8",
    )
    print(f"Adapter saved to: {args.output / 'adapter'}")


if __name__ == "__main__":
    main()
