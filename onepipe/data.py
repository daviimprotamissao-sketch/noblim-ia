"""Small, dependency-free helpers for leakage-free corpus partitioning."""


def split_index(token_count: int, block_size: int, validation_fraction: float = 0.1) -> int:
    """Return a boundary with enough disjoint bytes for train and validation."""
    if block_size < 1:
        raise ValueError("block_size must be positive")
    if not 0.0 < validation_fraction < 1.0:
        raise ValueError("validation_fraction must be between 0 and 1")
    minimum = block_size + 2
    if token_count < minimum * 2:
        raise ValueError(
            f"corpus must contain at least {minimum * 2} bytes for disjoint train and validation"
        )
    boundary = int(token_count * (1.0 - validation_fraction))
    return max(minimum, min(boundary, token_count - minimum))
