import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import torch

from onepipe.instruct import load_examples
from onepipe.model import ModelConfig, OnepipeLM


class OnepipeInstructionTests(unittest.TestCase):
    def test_only_response_tokens_receive_loss(self):
        with tempfile.TemporaryDirectory() as directory:
            data = Path(directory) / "pairs.jsonl"
            data.write_text(json.dumps({"prompt": "Responda em português", "response": "Olá, mundo!"}) + "\n", encoding="utf-8")
            examples = load_examples(data, block_size=32)
            inputs, labels = examples[0]
            self.assertTrue(any(token == -100 for token in labels))
            self.assertTrue(any(token != -100 for token in labels))
            self.assertEqual(len(inputs), 32)
            self.assertEqual(len(labels), 32)

    def test_one_step_instruction_tuning_saves_checkpoint(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            corpus = root / "corpus.txt"
            base = root / "base.pt"
            train, validation, output = root / "train.jsonl", root / "validation.jsonl", root / "instruct.pt"
            corpus.write_text("Onepipe aprende linguagem. " * 40, encoding="utf-8")
            subprocess.run([
                sys.executable, "-m", "onepipe.train", "--data", str(corpus),
                "--steps", "1", "--batch-size", "1", "--block-size", "16",
                "--width", "8", "--heads", "2", "--layers", "1",
                "--warmup-steps", "0", "--output", str(base),
            ], check=True, capture_output=True, text=True, timeout=90)
            train.write_text("\n".join(json.dumps({"prompt": f"Pergunta {i}", "response": f"Resposta {i}"}) for i in range(4)), encoding="utf-8")
            validation.write_text(json.dumps({"prompt": "Teste separado", "response": "Resposta validada"}), encoding="utf-8")
            subprocess.run([
                sys.executable, "-m", "onepipe.instruct", "--base-checkpoint", str(base),
                "--data", str(train), "--validation-data", str(validation),
                "--steps", "1", "--batch-size", "1", "--eval-batches", "1",
                "--eval-interval", "1", "--output", str(output),
            ], check=True, capture_output=True, text=True, timeout=90)
            saved = torch.load(output, map_location="cpu", weights_only=True)
            self.assertEqual(saved["training"]["stage"], "instruction_tuning")
            self.assertEqual(saved["training"]["loss_mask"], "response_only")
            model = OnepipeLM(ModelConfig(**saved["config"]))
            model.load_state_dict(saved["state_dict"], strict=True)


if __name__ == "__main__":
    unittest.main()
