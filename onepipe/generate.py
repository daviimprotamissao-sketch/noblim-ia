"""Sample text from a Onepipe checkpoint."""
import argparse
import torch
from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer import ByteTokenizer

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", required=True)
    parser.add_argument("--prompt", default="")
    parser.add_argument("--tokens", type=int, default=120)
    parser.add_argument("--temperature", type=float, default=0.8)
    args = parser.parse_args()
    if args.tokens < 0 or args.tokens > 2048:
        parser.error("tokens must be between 0 and 2048")
    checkpoint = torch.load(args.checkpoint, map_location="cpu", weights_only=True)
    if checkpoint.get("format") != "onepipe-checkpoint-v1" or checkpoint.get("tokenizer") != "utf8-byte-v1":
        raise ValueError("unsupported or invalid Onepipe checkpoint")
    model = OnepipeLM(ModelConfig(**checkpoint["config"]))
    model.load_state_dict(checkpoint["state_dict"]); model.eval()
    tokenizer = ByteTokenizer()
    prompt = tokenizer.encode(args.prompt) or [32]
    result = model.generate(torch.tensor([prompt], dtype=torch.long), args.tokens, args.temperature)[0].tolist()
    print(tokenizer.decode(result))

if __name__ == "__main__":
    main()
