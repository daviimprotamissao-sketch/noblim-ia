"""Evaluate a Onepipe V2 checkpoint on separate held-out text."""
import argparse, json, math
from pathlib import Path
import torch
from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer_bpe import BPETokenizer

@torch.inference_mode()
def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--checkpoint", required=True)
    p.add_argument("--data", required=True)
    p.add_argument("--batch-size", type=int, default=8)
    p.add_argument("--max-batches", type=int, default=100)
    a = p.parse_args()
    ckpt = torch.load(a.checkpoint, map_location="cpu", weights_only=True)
    if ckpt.get("format") != "onepipe-checkpoint-v2":
        p.error("expected a Onepipe V2 checkpoint")
    tok = BPETokenizer.from_dict(ckpt["tokenizer_state"])
    config = ModelConfig(**ckpt["config"])
    ids = torch.tensor(tok.encode(Path(a.data).read_text(encoding="utf-8")), dtype=torch.long)
    if ids.numel() <= config.block_size + 1:
        p.error("evaluation file is too small for this checkpoint context")
    device = "cuda" if torch.cuda.is_available() else "cpu"
    model = OnepipeLM(config).to(device).eval()
    model.load_state_dict(ckpt["state_dict"], strict=True)
    starts = list(range(0, ids.numel() - config.block_size - 1, config.block_size))[:a.max_batches * a.batch_size]
    total, count = 0.0, 0
    for offset in range(0, len(starts), a.batch_size):
        chosen = starts[offset:offset + a.batch_size]
        x = torch.stack([ids[i:i + config.block_size] for i in chosen]).to(device)
        y = torch.stack([ids[i + 1:i + config.block_size + 1] for i in chosen]).to(device)
        _, loss = model(x, y)
        total += float(loss) * len(chosen)
        count += len(chosen)
    if not count:
        p.error("no complete evaluation windows")
    mean = total / count
    print(json.dumps({"evaluation_loss": mean, "perplexity": math.exp(min(mean, 80)),
        "windows": count, "tokens_evaluated": count * config.block_size, "device": device,
        "checkpoint_format": ckpt["format"], "tokenizer": ckpt["tokenizer"]}, ensure_ascii=False))

if __name__ == "__main__":
    main()
