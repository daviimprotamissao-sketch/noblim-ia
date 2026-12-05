"""Deterministic byte-level BPE tokenizer; no external tokenizer dependency."""
from collections import Counter

class BPETokenizer:
    def __init__(self, merges=None):
        self.merges = [tuple(pair) for pair in (merges or [])]
        self._expanded = None

    @property
    def vocab_size(self):
        return 256 + len(self.merges)

    @classmethod
    def train(cls, text: str, vocab_size: int = 512, min_frequency: int = 2):
        if not isinstance(text, str):
            raise TypeError("text must be str")
        if not 256 <= vocab_size <= 65536:
            raise ValueError("vocab_size must be between 256 and 65536")
        tokens = list(text.encode("utf-8"))
        merges = []
        for _ in range(vocab_size - 256):
            counts = Counter(zip(tokens, tokens[1:]))
            if not counts:
                break
            pair, frequency = counts.most_common(1)[0]
            if frequency < min_frequency:
                break
            new_id = 256 + len(merges)
            merged, i = [], 0
            while i < len(tokens):
                if i + 1 < len(tokens) and (tokens[i], tokens[i + 1]) == pair:
                    merged.append(new_id)
                    i += 2
                else:
                    merged.append(tokens[i])
                    i += 1
            tokens = merged
            merges.append(pair)
        return cls(merges)

    def encode(self, text: str) -> list[int]:
        if not isinstance(text, str):
            raise TypeError("text must be str")
        tokens = list(text.encode("utf-8"))
        for index, pair in enumerate(self.merges):
            new_id, merged, i = 256 + index, [], 0
            while i < len(tokens):
                if i + 1 < len(tokens) and (tokens[i], tokens[i + 1]) == pair:
                    merged.append(new_id)
                    i += 2
                else:
                    merged.append(tokens[i])
                    i += 1
            tokens = merged
        return tokens

    def _expansion_table(self):
        if self._expanded is None:
            expanded = [bytes([i]) for i in range(256)]
            for left, right in self.merges:
                if left >= len(expanded) or right >= len(expanded):
                    raise ValueError("invalid BPE merge order")
                expanded.append(expanded[left] + expanded[right])
            self._expanded = expanded
        return self._expanded

    def decode(self, tokens: list[int]) -> str:
        table = self._expansion_table()
        try:
            raw = b"".join(table[token] for token in tokens)
        except (IndexError, TypeError) as exc:
            raise ValueError("token id is outside this tokenizer vocabulary") from exc
        return raw.decode("utf-8", errors="replace")

    def to_dict(self):
        return {"format": "onepipe-bpe-v1", "merges": [list(pair) for pair in self.merges]}

    @classmethod
    def from_dict(cls, payload):
        if not isinstance(payload, dict) or payload.get("format") != "onepipe-bpe-v1":
            raise ValueError("unsupported BPE tokenizer payload")
        merges = payload.get("merges")
        if not isinstance(merges, list):
            raise ValueError("BPE merges must be a list")
        return cls(merges)
