import unittest
from onepipe.tokenizer_bpe import BPETokenizer

class BPETokenizerTests(unittest.TestCase):
    def test_round_trip_portuguese(self):
        text = "Olá, Onepipe! Ação, coração e inteligência artificial."
        tok = BPETokenizer.train(text * 20, vocab_size=300)
        self.assertEqual(tok.decode(tok.encode(text)), text)

    def test_state_round_trip(self):
        text = "Noblim aprende português. " * 20
        tok = BPETokenizer.train(text, vocab_size=320)
        restored = BPETokenizer.from_dict(tok.to_dict())
        self.assertEqual(restored.decode(restored.encode(text)), text)
        self.assertEqual(restored.vocab_size, tok.vocab_size)

    def test_vocab_limit(self):
        with self.assertRaises(ValueError):
            BPETokenizer.train("teste", vocab_size=100)

if __name__ == "__main__":
    unittest.main()
