import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import torch

from onepipe.model import ModelConfig, OnepipeLM


class OnepipeModelTests(unittest.TestCase):
    def test_forward_backward_and_sampling(self):
        torch.manual_seed(7)
        model = OnepipeLM(ModelConfig(block_size=16, width=16, heads=4, layers=1, dropout=0.0))
        tokens = torch.randint(0, 256, (2, 8))
        targets = torch.randint(0, 256, (2, 8))
        logits, loss = model(tokens, targets)
        self.assertEqual(tuple(logits.shape), (2, 8, 256))
        self.assertIsNotNone(loss)
        loss.backward()
        generated = model.generate(tokens[:1, :4].clone(), max_new_tokens=2, temperature=1.0)
        self.assertEqual(tuple(generated.shape), (1, 6))

    def test_one_step_training_writes_a_reloadable_checkpoint(self):
        with tempfile.TemporaryDirectory() as directory:
            corpus = Path(directory) / "corpus.txt"
            checkpoint = Path(directory) / "onepipe.pt"
            corpus.write_text(("Noblim Onepipe aprende texto. " * 30), encoding="utf-8")
            subprocess.run([
                sys.executable, "-m", "onepipe.train",
                "--data", str(corpus), "--steps", "1", "--batch-size", "1",
                "--block-size", "8", "--width", "8", "--heads", "2",
                "--layers", "1", "--output", str(checkpoint),
            ], check=True, capture_output=True, text=True, timeout=90)
            saved = torch.load(checkpoint, map_location="cpu", weights_only=True)
            self.assertEqual(saved["format"], "onepipe-checkpoint-v1")
            self.assertTrue(saved["training"]["validation_is_disjoint"])
            model = OnepipeLM(ModelConfig(**saved["config"]))
            model.load_state_dict(saved["state_dict"], strict=True)


if __name__ == "__main__":
    unittest.main()
