import unittest
import torch
from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer_bpe import BPETokenizer

class OnepipeV2Tests(unittest.TestCase):
    def test_bpe_round_trip_and_checkpoint_state(self):
        text = "Olá, Noblim! A inteligência artificial aprende padrões. " * 12
        tokenizer = BPETokenizer.train(text, vocab_size=300)
        restored = BPETokenizer.from_dict(tokenizer.to_dict())
        self.assertEqual(restored.decode(restored.encode(text)), text)
        self.assertEqual(restored.vocab_size, tokenizer.vocab_size)

    def test_model_accepts_learned_vocabulary(self):
        text = "português e inteligência artificial " * 20
        tokenizer = BPETokenizer.train(text, vocab_size=280)
        ids = torch.tensor([tokenizer.encode(text[:40])], dtype=torch.long)
        config = ModelConfig(vocab_size=tokenizer.vocab_size, block_size=64, width=16, layers=1, heads=2)
        model = OnepipeLM(config)
        logits, loss = model(ids, ids)
        self.assertEqual(logits.shape[-1], tokenizer.vocab_size)
        self.assertTrue(torch.isfinite(loss))

if __name__ == "__main__":
    unittest.main()
