"""Generate a response from a Onepipe V2 checkpoint."""
import argparse
import torch
from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer_bpe import BPETokenizer

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--checkpoint", required=True)
    p.add_argument("--prompt", required=True)
    p.add_argument("--max-new-tokens", type=int, default=120)
    p.add_argument("--temperature", type=float, default=0.8)
    a = p.parse_args()
    ckpt = torch.load(a.checkpoint, map_location="cpu", weights_only=True)
    if ckpt.get("format") != "onepipe-checkpoint-v2":
        p.error("expected a Onepipe V2 checkpoint")
    tok = BPETokenizer.from_dict(ckpt["tokenizer_state"])
    config = ModelConfig(**ckpt["config"])
    device = "cuda" if torch.cuda.is_available() else "cpu"
    model = OnepipeLM(config).to(device).eval()
    model.load_state_dict(ckpt["state_dict"], strict=True)
    prompt = f"Usuário: {a.prompt.strip()}\nNoblim: "
    ids = tok.encode(prompt)[-config.block_size:]
    x = torch.tensor([ids], dtype=torch.long, device=device)
    torch.manual_seed(42)
    with torch.inference_mode():
        out = model.generate(x, max_new_tokens=a.max_new_tokens, temperature=a.temperature)
    print(tok.decode(out[0, len(ids):].tolist()))

if __name__ == "__main__":
    main()
