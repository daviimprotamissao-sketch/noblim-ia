"""Reversible UTF-8 byte tokenizer used by the Onepipe prototype."""

class ByteTokenizer:
    vocab_size = 256

    def encode(self, text: str) -> list[int]:
        if not isinstance(text, str):
            raise TypeError("text must be str")
        return list(text.encode("utf-8"))

    def decode(self, tokens: list[int]) -> str:
        if any(not isinstance(token, int) or token < 0 or token > 255 for token in tokens):
            raise ValueError("tokens must be integers between 0 and 255")
        return bytes(tokens).decode("utf-8", errors="replace")
