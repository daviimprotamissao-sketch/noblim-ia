from dataclasses import asdict, dataclass
import json
from pathlib import Path
@dataclass
class PhoenixConfig:
    model_name: str = "noblim/onepipe-phoenix-70m"
    vocab_size: int = 32000
    max_seq_len: int = 512
    d_model: int = 640
    n_layers: int = 10
    n_heads: int = 10
    ffn_dim: int = 1728
    dropout: float = 0.0
    rope_theta: float = 10000.0
    tie_embeddings: bool = True
    def validate(self):
        if self.d_model % self.n_heads or (self.d_model // self.n_heads) % 2: raise ValueError("invalid attention dimensions for RoPE")
        if self.vocab_size < 256 or self.max_seq_len < 8: raise ValueError("invalid vocabulary or context length")
        return self
    def save(self,path): Path(path).write_text(json.dumps(asdict(self),indent=2),encoding="utf-8")
    @classmethod
    def load(cls,path): return cls(**json.loads(Path(path).read_text(encoding="utf-8"))).validate()
