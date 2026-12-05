"""Response-only supervised fine-tuning for Onepipe V2 checkpoints."""
import argparse, hashlib, json, random
from pathlib import Path
import torch
from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer_bpe import BPETokenizer
from onepipe.train import save_checkpoint

def read_jsonl(path, tokenizer, block_size):
    records, fingerprints = [], set()
    for n, line in enumerate(Path(path).read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip():
            continue
        item = json.loads(line)
        if not isinstance(item, dict) or not isinstance(item.get("prompt"), str) or not isinstance(item.get("response"), str):
            raise ValueError(f"{path}:{n}: expected string prompt and response")
        prompt, response = item["prompt"].strip(), item["response"].strip()
        if not prompt or not response:
            raise ValueError(f"{path}:{n}: prompt/response cannot be empty")
        fingerprints.add(hashlib.sha256((prompt + "\0" + response).encode("utf-8")).hexdigest())
        prefix = tokenizer.encode(f"Usuário: {prompt}\nNoblim: ")
        target = tokenizer.encode(response + "\n")[:block_size]
        prefix = prefix[-max(1, block_size + 1 - len(target)):]
        seq = prefix + target
        inputs, labels = seq[:-1], seq[1:]
        start = len(prefix)
        labels[:max(0, start - 1)] = [-100] * max(0, start - 1)
        inputs, labels = inputs[:block_size], labels[:block_size]
        if not any(x != -100 for x in labels):
            raise ValueError(f"{path}:{n}: response was truncated")
        inputs += [0] * (block_size - len(inputs))
        labels += [-100] * (block_size - len(labels))
        records.append((inputs, labels))
    if not records:
        raise ValueError(f"{path}: no instruction examples")
    return records, fingerprints

@torch.inference_mode()
def validation_loss(model, examples, device):
    model.eval()
    total, count = 0.0, 0
    for start in range(0, len(examples), 8):
        batch = examples[start:start + 8]
        x = torch.tensor([r[0] for r in batch], device=device)
        y = torch.tensor([r[1] for r in batch], device=device)
        _, loss = model(x, y)
        n = int((y != -100).sum())
        total += float(loss) * n
        count += n
    return total / max(1, count)

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--base-checkpoint", required=True)
    p.add_argument("--data", required=True)
    p.add_argument("--validation-data", required=True)
    p.add_argument("--steps", type=int, default=500)
    p.add_argument("--batch-size", type=int, default=4)
    p.add_argument("--learning-rate", type=float, default=1e-5)
    p.add_argument("--eval-interval", type=int, default=50)
    p.add_argument("--output", default="artifacts/onepipe-v2-instruct.pt")
    a = p.parse_args()
    if min(a.steps, a.batch_size, a.eval_interval) < 1 or a.learning_rate <= 0:
        p.error("steps, batch-size and eval-interval must be positive")
    random.seed(42)
    torch.manual_seed(42)
    ckpt = torch.load(a.base_checkpoint, map_location="cpu", weights_only=True)
    if ckpt.get("format") != "onepipe-checkpoint-v2":
        p.error("SFT V2 requires a onepipe-checkpoint-v2 base checkpoint")
    tokenizer = BPETokenizer.from_dict(ckpt["tokenizer_state"])
    config = ModelConfig(**ckpt["config"])
    train, train_fp = read_jsonl(a.data, tokenizer, config.block_size)
    valid, valid_fp = read_jsonl(a.validation_data, tokenizer, config.block_size)
    if train_fp & valid_fp:
        p.error("training and validation records overlap")
    device = "cuda" if torch.cuda.is_available() else "cpu"
    model = OnepipeLM(config).to(device)
    model.load_state_dict(ckpt["state_dict"], strict=True)
    optimizer = torch.optim.AdamW(model.parameters(), lr=a.learning_rate, weight_decay=0.01)
    for step in range(1, a.steps + 1):
        model.train()
        chosen = random.choices(train, k=a.batch_size)
        x = torch.tensor([r[0] for r in chosen], device=device)
        y = torch.tensor([r[1] for r in chosen], device=device)
        optimizer.zero_grad(set_to_none=True)
        _, loss = model(x, y)
        loss.backward()
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        optimizer.step()
        if step == 1 or step % a.eval_interval == 0 or step == a.steps:
            print(f"step={step} train_response_loss={float(loss):.4f} validation_response_loss={validation_loss(model, valid, device):.4f}", flush=True)
    result = {"format": "onepipe-checkpoint-v2", "config": model.config_dict(),
        "state_dict": {k: v.detach().cpu() for k, v in model.state_dict().items()},
        "optimizer_state_dict": optimizer.state_dict(), "tokenizer": "onepipe-bpe-v1",
        "tokenizer_state": tokenizer.to_dict(),
        "training": {"stage": "instruction_tuning_v2", "steps": a.steps,
            "base_checkpoint_sha256": hashlib.sha256(Path(a.base_checkpoint).read_bytes()).hexdigest(),
            "train_sha256": hashlib.sha256(Path(a.data).read_bytes()).hexdigest(),
            "validation_sha256": hashlib.sha256(Path(a.validation_data).read_bytes()).hexdigest(),
            "train_examples": len(train), "validation_examples": len(valid), "loss_mask": "response_only"}}
    save_checkpoint(Path(a.output), result)
    print(f"saved={a.output}", flush=True)

if __name__ == "__main__":
    main()
