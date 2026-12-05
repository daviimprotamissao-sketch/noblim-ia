"""Reproducible from-scratch Onepipe pretraining with held-out validation.

This trainer never downloads pretrained weights or datasets. It consumes only
local UTF-8 text supplied by the operator.
"""
import argparse
import hashlib
import math
import os
import random
import tempfile
from pathlib import Path

import torch

from onepipe.data import split_index
from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer import ByteTokenizer


def batches(data: torch.Tensor, batch_size: int, block_size: int, device: str):
    if data.numel() <= block_size + 1:
        raise ValueError("corpus must contain more than block_size + 1 UTF-8 bytes")
    starts = torch.randint(0, data.numel() - block_size, (batch_size,))
    x = torch.stack([data[i:i + block_size] for i in starts]).to(device)
    y = torch.stack([data[i + 1:i + block_size + 1] for i in starts]).to(device)
    return x, y


@torch.inference_mode()
def evaluate(model, data, block_size, batch_size, max_batches, device):
    model.eval()
    if data.numel() <= block_size + 1:
        raise ValueError("validation corpus is too small")
    starts = list(range(0, data.numel() - block_size - 1, block_size))
    starts = starts[:max_batches]
    losses = []
    for offset in range(0, len(starts), batch_size):
        selected = starts[offset:offset + batch_size]
        x = torch.stack([data[i:i + block_size] for i in selected]).to(device)
        y = torch.stack([data[i + 1:i + block_size + 1] for i in selected]).to(device)
        _, loss = model(x, y)
        losses.append((float(loss), len(selected)))
    if not losses:
        raise ValueError("validation corpus produced no evaluation windows")
    return sum(loss * count for loss, count in losses) / sum(count for _, count in losses)


def corpus_sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def save_checkpoint(path: Path, payload: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, temporary = tempfile.mkstemp(prefix=path.name + ".", suffix=".tmp", dir=path.parent)
    os.close(fd)
    try:
        torch.save(payload, temporary)
        os.replace(temporary, path)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)


def learning_rate_at(step, total_steps, peak, warmup_steps, min_ratio):
    if warmup_steps and step <= warmup_steps:
        return peak * step / warmup_steps
    decay_steps = max(1, total_steps - warmup_steps)
    progress = min(1.0, max(0.0, (step - warmup_steps) / decay_steps))
    cosine = 0.5 * (1.0 + math.cos(math.pi * progress))
    return peak * (min_ratio + (1.0 - min_ratio) * cosine)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data", required=True, help="training UTF-8 text; use only data you are authorized to train on")
    parser.add_argument("--validation-data", help="separate held-out UTF-8 text; otherwise a disjoint tail split is used")
    parser.add_argument("--steps", type=int, default=2000, help="total optimizer steps, including resumed steps")
    parser.add_argument("--batch-size", type=int, default=16)
    parser.add_argument("--block-size", type=int, default=128)
    parser.add_argument("--width", type=int, default=128)
    parser.add_argument("--layers", type=int, default=4)
    parser.add_argument("--heads", type=int, default=4)
    parser.add_argument("--learning-rate", type=float, default=3e-4)
    parser.add_argument("--weight-decay", type=float, default=0.1)
    parser.add_argument("--warmup-steps", type=int, default=100)
    parser.add_argument("--min-lr-ratio", type=float, default=0.1)
    parser.add_argument("--grad-accumulation-steps", type=int, default=1)
    parser.add_argument("--eval-interval", type=int, default=100)
    parser.add_argument("--eval-batches", type=int, default=32)
    parser.add_argument("--save-every", type=int, default=500)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--resume", help="resume from a compatible Onepipe checkpoint")
    parser.add_argument("--output", default="artifacts/onepipe.pt")
    args = parser.parse_args()

    positive = (args.steps, args.batch_size, args.block_size, args.width, args.layers,
                args.heads, args.grad_accumulation_steps, args.eval_interval, args.eval_batches)
    if min(positive) < 1 or args.save_every < 0 or args.warmup_steps < 0:
        parser.error("training dimensions and intervals must be positive (save-every/warmup may be zero)")
    if not 0 < args.min_lr_ratio <= 1 or args.learning_rate <= 0 or args.weight_decay < 0:
        parser.error("invalid learning-rate or weight-decay configuration")

    random.seed(args.seed)
    torch.manual_seed(args.seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(args.seed)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    tokenizer = ByteTokenizer()
    train_path = Path(args.data)
    raw_train = train_path.read_text(encoding="utf-8")
    train_encoded = torch.tensor(tokenizer.encode(raw_train), dtype=torch.long)
    if args.validation_data:
        raw_validation = Path(args.validation_data).read_text(encoding="utf-8")
        validation_encoded = torch.tensor(tokenizer.encode(raw_validation), dtype=torch.long)
        if validation_encoded.numel() <= args.block_size + 1:
            parser.error("validation data must contain more than block-size + 1 bytes")
        train_data = train_encoded
        val_data = validation_encoded
        validation_is_disjoint = True
    else:
        try:
            split = split_index(train_encoded.numel(), args.block_size)
        except ValueError as exc:
            parser.error(str(exc))
        train_data, val_data = train_encoded[:split], train_encoded[split:]
        validation_is_disjoint = True

    config = ModelConfig(block_size=args.block_size, width=args.width, layers=args.layers, heads=args.heads)
    model = OnepipeLM(config).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.learning_rate, weight_decay=args.weight_decay)
    start_step = 0
    output = Path(args.output)
    train_hash = corpus_sha256(train_path)
    validation_hash = corpus_sha256(Path(args.validation_data)) if args.validation_data else None
    if args.resume:
        checkpoint = torch.load(args.resume, map_location="cpu", weights_only=True)
        if checkpoint.get("format") != "onepipe-checkpoint-v1":
            parser.error("resume checkpoint format is not supported")
        if checkpoint.get("config") != model.config_dict():
            parser.error("resume checkpoint model configuration does not match")
        previous_training = checkpoint.get("training", {})
        if previous_training.get("train_sha256") != train_hash:
            parser.error("resume checkpoint was trained on a different training corpus")
        if previous_training.get("validation_sha256") != validation_hash:
            parser.error("resume checkpoint validation corpus does not match")
        model.load_state_dict(checkpoint["state_dict"], strict=True)
        if "optimizer_state_dict" in checkpoint:
            optimizer.load_state_dict(checkpoint["optimizer_state_dict"])
        start_step = int(previous_training.get("global_step", 0))
        if start_step >= args.steps:
            parser.error("steps must be greater than the checkpoint's global_step")

    for step in range(start_step + 1, args.steps + 1):
        model.train()
        optimizer.zero_grad(set_to_none=True)
        accumulated_loss = 0.0
        for _ in range(args.grad_accumulation_steps):
            x, y = batches(train_data, args.batch_size, args.block_size, device)
            _, loss = model(x, y)
            (loss / args.grad_accumulation_steps).backward()
            accumulated_loss += float(loss.detach()) / args.grad_accumulation_steps
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        lr = learning_rate_at(step, args.steps, args.learning_rate, args.warmup_steps, args.min_lr_ratio)
        for group in optimizer.param_groups:
            group["lr"] = lr
        optimizer.step()

        should_evaluate = step == start_step + 1 or step % args.eval_interval == 0 or step == args.steps
        if should_evaluate:
            val_loss = evaluate(model, val_data, args.block_size, min(args.batch_size, 8),
                                args.eval_batches, device)
            print(f"step={step} train_loss={accumulated_loss:.4f} val_loss={val_loss:.4f} lr={lr:.7g} device={device}", flush=True)

        if args.save_every and step % args.save_every == 0 and step != args.steps:
            save_checkpoint(output, make_payload(model, optimizer, args, step, train_data, val_data,
                                                  train_hash, validation_hash, validation_is_disjoint))
    save_checkpoint(output, make_payload(model, optimizer, args, args.steps, train_data, val_data,
                                          train_hash, validation_hash, validation_is_disjoint))
    print(f"saved={output}")


def make_payload(model, optimizer, args, step, train_data, val_data, train_hash, validation_hash, disjoint):
    return {
        "format": "onepipe-checkpoint-v1",
        "config": model.config_dict(),
        "state_dict": {name: value.detach().cpu() for name, value in model.state_dict().items()},
        "optimizer_state_dict": optimizer.state_dict(),
        "tokenizer": "utf8-byte-v1",
        "training": {
            "steps": step, "global_step": step, "seed": args.seed,
            "corpus_bytes": int(train_data.numel() + val_data.numel()),
            "train_bytes": int(train_data.numel()), "validation_bytes": int(val_data.numel()),
            "validation_is_disjoint": disjoint, "train_sha256": train_hash,
            "validation_sha256": validation_hash, "learning_rate": args.learning_rate,
            "weight_decay": args.weight_decay, "warmup_steps": args.warmup_steps,
            "grad_accumulation_steps": args.grad_accumulation_steps,
        },
    }


if __name__ == "__main__":
    main()
