import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
NOTEBOOK = ROOT / "notebooks" / "Onepipe_Training_Colab.ipynb"

class TrainingNotebookTests(unittest.TestCase):
    def test_notebook_is_valid_json_and_has_cells(self):
        notebook = json.loads(NOTEBOOK.read_text(encoding="utf-8"))
        self.assertEqual(notebook.get("nbformat"), 4)
        self.assertTrue(notebook.get("cells"))

    def test_downloaded_sft_files_exist_in_repository(self):
        notebook = json.loads(NOTEBOOK.read_text(encoding="utf-8"))
        code = "\n".join(
            "".join(cell.get("source", []))
            for cell in notebook["cells"] if cell.get("cell_type") == "code"
        )
        expected = {
            "instructions-v2-train.jsonl",
            "instructions-v2-validation.jsonl",
            "multilingual-instructions-train-v1.jsonl",
            "multilingual-instructions-validation-v1.jsonl",
        }
        for filename in expected:
            self.assertTrue((ROOT / "data" / "sft" / filename).is_file(), filename)
            self.assertIn(filename, code)
        self.assertNotIn("instructions-train.jsonl", code.replace("instructions-v2-train.jsonl", ""))
        self.assertNotIn("instructions-validation.jsonl", code.replace("instructions-v2-validation.jsonl", ""))

    def test_sft_download_destinations_match_trainer_inputs(self):
        notebook = json.loads(NOTEBOOK.read_text(encoding="utf-8"))
        code = "\n".join(
            "".join(cell.get("source", []))
            for cell in notebook["cells"] if cell.get("cell_type") == "code"
        )
        self.assertIn("'--data', TRAIN_JSONL", code)
        self.assertIn("'--validation-data', VAL_JSONL", code)
        self.assertIn("'--data', '/content/instructions-v2-train.jsonl'", code)
        self.assertIn("'--validation-data', '/content/instructions-v2-validation.jsonl'", code)

if __name__ == "__main__":
    unittest.main()
