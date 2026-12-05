"""Run a deterministic prompt suite against Onepipe V2 checkpoints."""
import argparse
import json
from pathlib import Path
import torch
from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer_bpe import BPETokenizer

DEFAULT_PROMPTS = [
    "Explique o que é inteligência artificial em linguagem simples.",
    "Qual é a diferença entre memória RAM e armazenamento?",
    "Quanto é 15 vezes 7? Mostre a conta.",
    "Escreva uma função Python que some dois números.",
    "O que você deve fazer quando não sabe a resposta?"
]

def load(path, device):
    ckpt = torch.load(path, map_location="cpu", weights_only=True)
    if ckpt.get("format") != "onepipe-checkpoint-v2":
        raise ValueError(f"{path}: expected Onepipe V2 checkpoint")
    tokenizer = BPETokenizer.from_dict(ckpt["tokenizer_state"])
    model = OnepipeLM(ModelConfig(**ckpt["config"])).to(device).eval()
    model.load_state_dict(ckpt["state_dict"], strict=True)
    return model, tokenizer

@torch.inference_mode()
def greedy_answer(model, tokenizer, prompt, device, max_new_tokens):
    text = f"Usuário: {prompt.strip()}\nNoblim: "
    ids = tokenizer.encode(text)[-model.config.block_size:]
    tokens = torch.tensor([ids], dtype=torch.long, device=device)
    for _ in range(max_new_tokens):
        context = tokens[:, -model.config.block_size:]
        logits, _ = model(context)
        next_id = logits[:, -1, :].argmax(dim=-1, keepdim=True)
        tokens = torch.cat((tokens, next_id), dim=1)
    return tokenizer.decode(tokens[0, len(ids):].tolist())

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--base", required=True)
    p.add_argument("--instruct", required=True)
    p.add_argument("--output", default="onepipe-v2-benchmark.json")
    p.add_argument("--max-new-tokens", type=int, default=100)
    a = p.parse_args()
    device = "cuda" if torch.cuda.is_available() else "cpu"
    base, base_tok = load(a.base, device)
    instruct, instruct_tok = load(a.instruct, device)
    if base_tok.to_dict() != instruct_tok.to_dict():
        p.error("base and instruct checkpoints must use the exact same tokenizer")
    results = []
    for prompt in DEFAULT_PROMPTS:
        results.append({"prompt": prompt,
            "base": greedy_answer(base, base_tok, prompt, device, a.max_new_tokens),
            "instruct": greedy_answer(instruct, instruct_tok, prompt, device, a.max_new_tokens)})
    report = {"device": device, "base_checkpoint": a.base, "instruct_checkpoint": a.instruct,
              "method": "greedy decoding; qualitative comparison only", "results": results}
    Path(a.output).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    print(f"\nRelatório salvo em: {a.output}")

if __name__ == "__main__":
    main()
