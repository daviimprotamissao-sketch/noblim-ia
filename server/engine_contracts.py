"""Provider-neutral contracts for Noblim's future native engines.

These protocols intentionally do not claim that an engine exists. Concrete
implementations must be independently tested before being registered.
"""
from dataclasses import dataclass
from typing import Any, Protocol


@dataclass(frozen=True)
class EngineCapability:
    name: str
    modalities: tuple[str, ...]
    operations: tuple[str, ...]


@dataclass(frozen=True)
class EngineRequest:
    user_id: str
    operation: str
    input_ref: str
    options: dict[str, Any]


@dataclass(frozen=True)
class EngineResult:
    status: str
    output_refs: tuple[str, ...] = ()
    message: str = ""


class NativeEngine(Protocol):
    @property
    def capability(self) -> EngineCapability: ...

    def execute(self, request: EngineRequest) -> EngineResult: ...


class EngineRegistry:
    def __init__(self) -> None:
        self._engines: dict[str, NativeEngine] = {}

    def register(self, engine: NativeEngine) -> None:
        name = engine.capability.name
        if not name or name in self._engines:
            raise ValueError("engine name must be unique and non-empty")
        self._engines[name] = engine

    def describe(self) -> list[dict[str, Any]]:
        return [
            {"name": item.capability.name,
             "modalities": list(item.capability.modalities),
             "operations": list(item.capability.operations)}
            for item in self._engines.values()
        ]

    def get(self, name: str) -> NativeEngine:
        try:
            return self._engines[name]
        except KeyError as exc:
            raise LookupError(f"engine is not installed: {name}") from exc
