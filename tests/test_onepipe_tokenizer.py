import unittest
from onepipe.tokenizer import ByteTokenizer

class ByteTokenizerTests(unittest.TestCase):
    def test_round_trip_portuguese_and_emoji(self):
        value = "Olá, Noblim! 🌹"
        tokenizer = ByteTokenizer()
        self.assertEqual(tokenizer.decode(tokenizer.encode(value)), value)

    def test_empty_text(self):
        tokenizer = ByteTokenizer()
        self.assertEqual(tokenizer.decode(tokenizer.encode("")), "")

    def test_rejects_out_of_range_tokens(self):
        with self.assertRaises(ValueError):
            ByteTokenizer().decode([256])

if __name__ == "__main__":
    unittest.main()
