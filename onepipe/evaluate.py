"""Evaluate a trained Onepipe checkpoint on a held-out UTF-8 text file."""
import argparse
import math
from pathlib import Path

import torch

from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer import ByteTokenizer


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", required=True)
    parser.add_argument("--data", required=True)
    parser.add_argument("--batch-size", type=int, default=8)
    parser.add_argument("--max-batches", type=int, default=100)
    args = parser.parse_args()
    if args.batch_size < 1 or args.max_batches < 1:
        parser.error("batch-size and max-batches must be positive")

    checkpoint = torch.load(args.checkpoint, map_location="cpu", weights_only=True)
    if checkpoint.get("format") != "onepipe-checkpoint-v1" or checkpoint.get("tokenizer") != "utf8-byte-v1":
        raise ValueError("unsupported Onepipe checkpoint")
    config = ModelConfig(**checkpoint["config"])
    tokens = ByteTokenizer().encode(Path(args.data).read_text(encoding="utf-8"))
    if len(tokens) <= config.block_size + 1:
        raise ValueError("evaluation corpus must exceed block_size + 1 bytes")

    device = "cuda" if torch.cuda.is_available() else "cpu"
    model = OnepipeLM(config).to(device)
    model.load_state_dict(checkpoint["state_dict"], strict=True)
    model.eval()
    data = torch.tensor(tokens, dtype=torch.long)
    losses = []
    with torch.inference_mode():
        for _ in range(args.max_batches):
            starts = torch.randint(0, data.numel() - config.block_size - 1, (args.batch_size,))
            x = torch.stack([data[i:i + config.block_size] for i in starts]).to(device)
            y = torch.stack([data[i + 1:i + config.block_size + 1] for i in starts]).to(device)
            _, loss = model(x, y)
            losses.append(float(loss))
    mean_loss = sum(losses) / len(losses)
    print({"evaluation_loss": mean_loss, "perplexity": math.exp(min(mean_loss, 80)), "batches": len(losses), "device": device})


if __name__ == "__main__":
    main()
