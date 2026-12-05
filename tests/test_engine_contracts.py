import unittest

from server.engine_contracts import EngineCapability, EngineRegistry


class FakeEngine:
    capability = EngineCapability("test", ("text",), ("summarize",))

    def execute(self, request):
        raise NotImplementedError


class EngineContractsTests(unittest.TestCase):
    def test_registry_describes_installed_engines(self):
        registry = EngineRegistry()
        registry.register(FakeEngine())
        self.assertEqual(registry.describe(), [{
            "name": "test", "modalities": ["text"], "operations": ["summarize"]
        }])

    def test_duplicate_engine_names_are_rejected(self):
        registry = EngineRegistry()
        registry.register(FakeEngine())
        with self.assertRaises(ValueError):
            registry.register(FakeEngine())

    def test_missing_engine_is_not_faked(self):
        registry = EngineRegistry()
        with self.assertRaises(LookupError):
            registry.get("image")


if __name__ == "__main__":
    unittest.main()
