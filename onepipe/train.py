"""Train Onepipe from random initialization on a UTF-8 text corpus."""
import argparse
import random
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


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", required=True, help="UTF-8 text file you have rights to use")
    parser.add_argument("--steps", type=int, default=2000)
    parser.add_argument("--batch-size", type=int, default=16)
    parser.add_argument("--block-size", type=int, default=128)
    parser.add_argument("--width", type=int, default=128)
    parser.add_argument("--layers", type=int, default=4)
    parser.add_argument("--heads", type=int, default=4)
    parser.add_argument("--learning-rate", type=float, default=3e-4)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--output", default="artifacts/onepipe.pt")
    args = parser.parse_args()
    if args.steps < 1 or args.batch_size < 1:
        parser.error("steps and batch-size must be positive")
    random.seed(args.seed)
    torch.manual_seed(args.seed)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    tokenizer = ByteTokenizer()
    raw = Path(args.data).read_text(encoding="utf-8")
    encoded = torch.tensor(tokenizer.encode(raw), dtype=torch.long)
    try:
        split = split_index(encoded.numel(), args.block_size)
    except ValueError as exc:
        parser.error(str(exc))
    train_data, val_data = encoded[:split], encoded[split:]
    config = ModelConfig(block_size=args.block_size, width=args.width, layers=args.layers, heads=args.heads)
    model = OnepipeLM(config).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.learning_rate)
    for step in range(1, args.steps + 1):
        model.train()
        x, y = batches(train_data, args.batch_size, args.block_size, device)
        _, loss = model(x, y)
        optimizer.zero_grad(set_to_none=True)
        loss.backward()
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        optimizer.step()
        if step == 1 or step % 100 == 0:
            model.eval()
            with torch.no_grad():
                vx, vy = batches(val_data, min(args.batch_size, 8), args.block_size, device)
                _, val_loss = model(vx, vy)
            print(f"step={step} train_loss={loss.item():.4f} val_loss={val_loss.item():.4f} device={device}", flush=True)
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    torch.save({
        "format": "onepipe-checkpoint-v1",
        "config": model.config_dict(),
        "state_dict": model.cpu().state_dict(),
        "tokenizer": "utf8-byte-v1",
        "training": {
            "steps": args.steps,
            "seed": args.seed,
            "corpus_bytes": int(encoded.numel()),
            "train_bytes": int(train_data.numel()),
            "validation_bytes": int(val_data.numel()),
            "validation_is_disjoint": True,
        },
    }, output)
    print(f"saved={output}")


if __name__ == "__main__":
    main()
