"""Deterministic held-out next-byte evaluation for Onepipe checkpoints."""
import argparse
import json
import math
from pathlib import Path

import torch

from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer import ByteTokenizer


@torch.inference_mode()
def evaluate(model, data, block_size, batch_size, max_batches, device):
    model.eval()
    starts = list(range(0, data.numel() - block_size - 1, block_size))
    starts = starts[:max_batches * batch_size]
    if not starts:
        raise ValueError("evaluation corpus produced no complete windows")
    weighted_loss = 0.0
    evaluated = 0
    for offset in range(0, len(starts), batch_size):
        selected = starts[offset:offset + batch_size]
        x = torch.stack([data[i:i + block_size] for i in selected]).to(device)
        y = torch.stack([data[i + 1:i + block_size + 1] for i in selected]).to(device)
        _, loss = model(x, y)
        count = len(selected) * block_size
        weighted_loss += float(loss) * count
        evaluated += count
    mean_loss = weighted_loss / evaluated
    return {"evaluation_loss": mean_loss, "perplexity": math.exp(min(mean_loss, 80)),
            "bytes_evaluated": evaluated, "windows": len(starts)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--checkpoint", required=True)
    parser.add_argument("--data", required=True, help="held-out UTF-8 text not used for training")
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
    data = torch.tensor(tokens, dtype=torch.long)
    report = evaluate(model, data, config.block_size, args.batch_size, args.max_batches, device)
    report.update({"device": device, "checkpoint_format": checkpoint["format"],
                   "tokenizer": checkpoint["tokenizer"]})
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()
