"""Train Onepipe V2 from random initialization with a learned byte-level BPE tokenizer."""
import argparse
import hashlib
import math
import random
from pathlib import Path
import torch
from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer_bpe import BPETokenizer
from onepipe.train import save_checkpoint

def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()

def batches(data, batch_size, block_size, device):
    if data.numel() <= block_size + 1:
        raise ValueError("training corpus is too small for the selected context")
    starts = torch.randint(0, data.numel() - block_size, (batch_size,))
    x = torch.stack([data[i:i + block_size] for i in starts]).to(device)
    y = torch.stack([data[i + 1:i + block_size + 1] for i in starts]).to(device)
    return x, y

@torch.inference_mode()
def evaluate(model, data, block_size, batch_size, max_batches, device):
    model.eval()
    starts = list(range(0, data.numel() - block_size - 1, block_size))[:max_batches * batch_size]
    if not starts:
        raise ValueError("validation corpus produced no complete evaluation windows")
    total, count = 0.0, 0
    for offset in range(0, len(starts), batch_size):
        selected = starts[offset:offset + batch_size]
        x = torch.stack([data[i:i + block_size] for i in selected]).to(device)
        y = torch.stack([data[i + 1:i + block_size + 1] for i in selected]).to(device)
        _, loss = model(x, y)
        total += float(loss) * len(selected)
        count += len(selected)
    return total / count

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--data", required=True)
    p.add_argument("--validation-data", required=True)
    p.add_argument("--steps", type=int, default=5000)
    p.add_argument("--batch-size", type=int, default=8)
    p.add_argument("--block-size", type=int, default=256)
    p.add_argument("--width", type=int, default=192)
    p.add_argument("--layers", type=int, default=4)
    p.add_argument("--heads", type=int, default=4)
    p.add_argument("--vocab-size", type=int, default=512)
    p.add_argument("--tokenizer-sample-bytes", type=int, default=200000)
    p.add_argument("--learning-rate", type=float, default=3e-4)
    p.add_argument("--warmup-steps", type=int, default=200)
    p.add_argument("--eval-interval", type=int, default=250)
    p.add_argument("--eval-batches", type=int, default=32)
    p.add_argument("--save-every", type=int, default=1000)
    p.add_argument("--seed", type=int, default=42)
    p.add_argument("--output", default="artifacts/onepipe-v2-base.pt")
    a = p.parse_args()
    if min(a.steps, a.batch_size, a.block_size, a.width, a.layers, a.heads, a.vocab_size, a.eval_interval, a.eval_batches) < 1:
        p.error("training dimensions and intervals must be positive")
    if a.tokenizer_sample_bytes < 1000:
        p.error("tokenizer-sample-bytes must be at least 1000")
    random.seed(a.seed)
    torch.manual_seed(a.seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(a.seed)
    train_path, val_path = Path(a.data), Path(a.validation_data)
    train_text = train_path.read_text(encoding="utf-8")
    val_text = val_path.read_text(encoding="utf-8")
    sample_bytes = train_text.encode("utf-8")[:a.tokenizer_sample_bytes]
    tokenizer_sample = sample_bytes.decode("utf-8", errors="ignore")
    tokenizer = BPETokenizer.train(tokenizer_sample, a.vocab_size)
    train_ids = torch.tensor(tokenizer.encode(train_text), dtype=torch.long)
    val_ids = torch.tensor(tokenizer.encode(val_text), dtype=torch.long)
    if min(train_ids.numel(), val_ids.numel()) <= a.block_size + 1:
        p.error("train and validation files must each exceed block-size + 1 tokens")
    device = "cuda" if torch.cuda.is_available() else "cpu"
    config = ModelConfig(vocab_size=tokenizer.vocab_size, block_size=a.block_size, width=a.width, layers=a.layers, heads=a.heads)
    model = OnepipeLM(config).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=a.learning_rate, weight_decay=0.1)
    output = Path(a.output)
    for step in range(1, a.steps + 1):
        model.train()
        optimizer.zero_grad(set_to_none=True)
        x, y = batches(train_ids, a.batch_size, a.block_size, device)
        _, loss = model(x, y)
        loss.backward()
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        if a.warmup_steps and step <= a.warmup_steps:
            lr = a.learning_rate * step / a.warmup_steps
        else:
            progress = (step - a.warmup_steps) / max(1, a.steps - a.warmup_steps)
            lr = a.learning_rate * (0.1 + 0.9 * 0.5 * (1 + math.cos(math.pi * min(1, max(0, progress)))))
        for group in optimizer.param_groups:
            group["lr"] = lr
        optimizer.step()
        if step == 1 or step % a.eval_interval == 0 or step == a.steps:
            val_loss = evaluate(model, val_ids, a.block_size, a.batch_size, a.eval_batches, device)
            print(f"step={step} train_loss={float(loss):.4f} val_loss={val_loss:.4f} lr={lr:.7g} device={device}", flush=True)
        if a.save_every and step % a.save_every == 0 and step != a.steps:
            save_checkpoint(output, payload(model, optimizer, tokenizer, a, step, train_path, val_path, len(sample_bytes)))
    save_checkpoint(output, payload(model, optimizer, tokenizer, a, a.steps, train_path, val_path, len(sample_bytes)))
    print(f"saved={output}", flush=True)

def payload(model, optimizer, tokenizer, args, step, train_path, val_path, tokenizer_training_bytes):
    return {
        "format": "onepipe-checkpoint-v2", "config": model.config_dict(),
        "state_dict": {k: v.detach().cpu() for k, v in model.state_dict().items()},
        "optimizer_state_dict": optimizer.state_dict(), "tokenizer": "onepipe-bpe-v1",
        "tokenizer_state": tokenizer.to_dict(),
        "training": {"stage": "pretraining_v2", "global_step": step, "seed": args.seed,
            "train_sha256": digest(train_path), "validation_sha256": digest(val_path),
            "train_tokens": len(tokenizer.encode(train_path.read_text(encoding="utf-8"))),
            "validation_tokens": len(tokenizer.encode(val_path.read_text(encoding="utf-8"))),
            "validation_is_separate_file": True, "vocab_size": tokenizer.vocab_size,
            "tokenizer_training_bytes": tokenizer_training_bytes,
            "block_size": args.block_size, "width": args.width, "layers": args.layers, "heads": args.heads}
    }

if __name__ == "__main__":
    main()
