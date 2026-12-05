import json
import unittest
from pathlib import Path


class OnepipeColabNotebookTests(unittest.TestCase):
    def test_training_notebook_is_valid_and_uses_gpu_pipeline(self):
        path = Path(__file__).parents[1] / "notebooks" / "Onepipe_Training_Colab.ipynb"
        notebook = json.loads(path.read_text(encoding="utf-8"))
        self.assertEqual(notebook["nbformat"], 4)
        self.assertGreaterEqual(len(notebook["cells"]), 10)
        code = "\n".join(
            "".join(cell.get("source", []))
            for cell in notebook["cells"]
            if cell.get("cell_type") == "code"
        )
        self.assertIn("torch.cuda.is_available()", code)
        self.assertIn("onepipe.prepare_corpus", code)
        self.assertIn("onepipe.train", code)
        self.assertIn("onepipe.evaluate", code)
        self.assertIn("onepipe.instruct", code)
        self.assertIn("onepipe.train_v2", code)
        self.assertIn("onepipe.evaluate_v2", code)
        self.assertIn("onepipe.instruct_v2", code)
        self.assertIn("onepipe.generate_v2", code)
        self.assertIn("onepipe.benchmark_v2", code)


if __name__ == "__main__":
    unittest.main()
