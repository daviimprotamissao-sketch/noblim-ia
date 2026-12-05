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
                "--layers", "1", "--warmup-steps", "0", "--output", str(checkpoint),
            ], check=True, capture_output=True, text=True, timeout=90)
            saved = torch.load(checkpoint, map_location="cpu", weights_only=True)
            self.assertEqual(saved["format"], "onepipe-checkpoint-v1")
            self.assertTrue(saved["training"]["validation_is_disjoint"])
            self.assertEqual(saved["training"]["global_step"], 1)
            model = OnepipeLM(ModelConfig(**saved["config"]))
            model.load_state_dict(saved["state_dict"], strict=True)

    def test_training_supports_separate_validation_and_rejects_resume_data_mismatch(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            train, validation, checkpoint = root / "train.txt", root / "validation.txt", root / "onepipe.pt"
            train.write_text("Treinamento independente. " * 50, encoding="utf-8")
            validation.write_text("Validação separada. " * 50, encoding="utf-8")
            command = [
                sys.executable, "-m", "onepipe.train", "--data", str(train),
                "--validation-data", str(validation), "--steps", "1",
                "--batch-size", "1", "--block-size", "8", "--width", "8",
                "--heads", "2", "--layers", "1", "--warmup-steps", "0",
                "--output", str(checkpoint),
            ]
            subprocess.run(command, check=True, capture_output=True, text=True, timeout=90)
            saved = torch.load(checkpoint, map_location="cpu", weights_only=True)
            self.assertTrue(saved["training"]["validation_is_disjoint"])
            train.write_text("Alteração de corpus incompatível. " * 50, encoding="utf-8")
            failed = subprocess.run(command + ["--resume", str(checkpoint)], capture_output=True, text=True, timeout=30)
            self.assertNotEqual(failed.returncode, 0)
            self.assertIn("different training corpus", failed.stderr)


if __name__ == "__main__":
    unittest.main()
