import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


class WorkerPackagingTests(unittest.TestCase):
    def test_dockerfile_uses_existing_dependency_manifests(self):
        dockerfile = (ROOT / "worker" / "Dockerfile").read_text(encoding="utf-8")
        self.assertTrue((ROOT / "requirements-api.txt").is_file())
        self.assertTrue((ROOT / "requirements-train.txt").is_file())
        self.assertIn("COPY requirements-api.txt", dockerfile)
        self.assertIn("COPY requirements-train.txt", dockerfile)
        self.assertNotIn("COPY requirements.txt", dockerfile)


if __name__ == "__main__":
    unittest.main()
