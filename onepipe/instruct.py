"""Supervised instruction tuning for Onepipe's own random-initialized checkpoint.

JSONL records have exactly the useful fields {"prompt": "...", "response": "..."}.
Loss is applied only to response tokens; prompt tokens are context, not targets.
"""
import argparse
import hashlib
import json
import random
from pathlib import Path

import torch

from onepipe.model import ModelConfig, OnepipeLM
from onepipe.train import save_checkpoint
from onepipe.tokenizer import ByteTokenizer


def file_sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def load_examples(path: Path, block_size: int, return_fingerprints: bool = False):
    tokenizer = ByteTokenizer()
    examples = []
    fingerprints = set()
    for line_number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip():
            continue
        try:
            record = json.loads(line)
        except json.JSONDecodeError as exc:
            raise ValueError(f"{path}:{line_number}: invalid JSONL record") from exc
        if not isinstance(record, dict) or not isinstance(record.get("prompt"), str) or not isinstance(record.get("response"), str):
            raise ValueError(f"{path}:{line_number}: each record needs string prompt and response")
        prompt_text, response_text = record["prompt"].strip(), record["response"].strip()
        if not prompt_text or not response_text:
            raise ValueError(f"{path}:{line_number}: prompt and response cannot be empty")
        fingerprints.add(hashlib.sha256((prompt_text + "\\0" + response_text).encode("utf-8")).hexdigest())
        prefix = tokenizer.encode(f"Usuário: {prompt_text}\nNoblim: ")
        response = tokenizer.encode(response_text + "\n")
        response = response[:block_size]
        prompt_budget = max(1, block_size + 1 - len(response))
        prefix = prefix[-prompt_budget:]
        sequence = prefix + response
        if len(sequence) < 2:
            raise ValueError(f"{path}:{line_number}: example is too short")
        inputs = sequence[:-1]
        labels = sequence[1:]
        response_start = len(prefix)
        labels[:max(0, response_start - 1)] = [-100] * max(0, response_start - 1)
        if not any(label != -100 for label in labels):
            raise ValueError(f"{path}:{line_number}: no response targets remain after truncation")
        inputs = inputs[:block_size]
        labels = labels[:block_size]
        inputs += [0] * (block_size - len(inputs))
        labels += [-100] * (block_size - len(labels))
        examples.append((inputs, labels))
    if not examples:
        raise ValueError(f"{path}: no usable instruction examples")
    return (examples, fingerprints) if return_fingerprints else examples


def batch(examples, batch_size, device):
    selected = random.choices(examples, k=batch_size)
    x = torch.tensor([item[0] for item in selected], dtype=torch.long, device=device)
    y = torch.tensor([item[1] for item in selected], dtype=torch.long, device=device)
    return x, y


@torch.inference_mode()
def evaluate(model, examples, batch_size, batches, device):
    model.eval()
    losses = []
    weighted_loss = 0.0
    target_count = 0
    for offset in range(0, len(examples), batch_size):
        selected = examples[offset:offset + batch_size]
        x = torch.tensor([item[0] for item in selected], dtype=torch.long, device=device)
        y = torch.tensor([item[1] for item in selected], dtype=torch.long, device=device)
        _, loss = model(x, y)
        count = int((y != -100).sum())
        weighted_loss += float(loss) * count
        target_count += count
    if target_count == 0:
        raise ValueError("validation dataset has no response targets")
    return weighted_loss / target_count


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-checkpoint", required=True)
    parser.add_argument("--data", required=True, help="training instruction JSONL")
    parser.add_argument("--validation-data", required=True, help="separate held-out instruction JSONL")
    parser.add_argument("--steps", type=int, default=500)
    parser.add_argument("--batch-size", type=int, default=8)
    parser.add_argument("--grad-accumulation-steps", type=int, default=1)
    parser.add_argument("--learning-rate", type=float, default=5e-5)
    parser.add_argument("--eval-interval", type=int, default=50)
    parser.add_argument("--eval-batches", type=int, default=8)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--output", default="artifacts/onepipe-instruct.pt")
    args = parser.parse_args()
    if min(args.steps, args.batch_size, args.grad_accumulation_steps, args.eval_interval, args.eval_batches) < 1:
        parser.error("steps, batch size, accumulation, and evaluation settings must be positive")
    if args.learning_rate <= 0:
        parser.error("learning-rate must be positive")

    random.seed(args.seed)
    torch.manual_seed(args.seed)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    base_path, train_path, validation_path = map(Path, (args.base_checkpoint, args.data, args.validation_data))
    checkpoint = torch.load(base_path, map_location="cpu", weights_only=True)
    if checkpoint.get("format") != "onepipe-checkpoint-v1" or checkpoint.get("tokenizer") != "utf8-byte-v1":
        parser.error("base checkpoint format/tokenizer is not supported")
    config = ModelConfig(**checkpoint["config"])
    train_examples, train_fingerprints = load_examples(train_path, config.block_size, return_fingerprints=True)
    validation_examples, validation_fingerprints = load_examples(validation_path, config.block_size, return_fingerprints=True)
    if train_fingerprints & validation_fingerprints:
        parser.error("training and validation instruction records must be disjoint")
    model = OnepipeLM(config).to(device)
    model.load_state_dict(checkpoint["state_dict"], strict=True)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.learning_rate, weight_decay=0.01)

    for step in range(1, args.steps + 1):
        model.train()
        optimizer.zero_grad(set_to_none=True)
        train_loss = 0.0
        for _ in range(args.grad_accumulation_steps):
            x, y = batch(train_examples, args.batch_size, device)
            _, loss = model(x, y)
            (loss / args.grad_accumulation_steps).backward()
            train_loss += float(loss.detach()) / args.grad_accumulation_steps
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        optimizer.step()
        if step == 1 or step % args.eval_interval == 0 or step == args.steps:
            val_loss = evaluate(model, validation_examples, min(args.batch_size, 8), args.eval_batches, device)
            print(f"step={step} train_response_loss={train_loss:.4f} validation_response_loss={val_loss:.4f} device={device}", flush=True)

    output = Path(args.output)
    payload = {
        "format": "onepipe-checkpoint-v1",
        "config": model.config_dict(),
        "state_dict": {name: value.detach().cpu() for name, value in model.state_dict().items()},
        "optimizer_state_dict": optimizer.state_dict(),
        "tokenizer": "utf8-byte-v1",
        "training": {
            "stage": "instruction_tuning", "steps": args.steps, "seed": args.seed,
            "base_checkpoint_sha256": file_sha256(base_path),
            "train_sha256": file_sha256(train_path),
            "validation_sha256": file_sha256(validation_path),
            "train_examples": len(train_examples), "validation_examples": len(validation_examples),
            "validation_is_separate_file": True, "loss_mask": "response_only",
        },
    }
    save_checkpoint(output, payload)
    print(f"saved={output}")


if __name__ == "__main__":
    main()
