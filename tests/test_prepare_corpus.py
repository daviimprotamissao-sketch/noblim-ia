import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from onepipe.prepare_corpus import collect_documents, normalize_document


class CorpusPreparationTests(unittest.TestCase):
    def test_normalizes_whitespace_and_nulls(self):
        self.assertEqual(normalize_document("  Olá\x00   mundo\n aqui "), "Olá mundo aqui")

    def test_deduplicates_documents_and_tracks_sources(self):
        with tempfile.TemporaryDirectory() as directory:
            source = Path(directory) / "a.txt"
            paragraph = "Documento de treinamento válido com conteúdo suficiente."
            source.write_text(paragraph + "\n\n" + paragraph, encoding="utf-8")
            documents, skipped, sources = collect_documents([source], 10)
            self.assertEqual(len(documents), 1)
            self.assertEqual(skipped, 0)
            self.assertEqual(len(sources), 1)

    def test_cli_creates_disjoint_document_splits_and_manifest(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / "corpus.txt"
            source.write_text("\n\n".join(
                f"Documento {i} com conteúdo único e suficiente para avaliação." for i in range(30)
            ), encoding="utf-8")
            output = root / "prepared"
            subprocess.run([
                sys.executable, "-m", "onepipe.prepare_corpus",
                "--input", str(source), "--output-dir", str(output),
                "--validation-fraction", "0.2", "--min-chars", "10",
            ], check=True, capture_output=True, text=True, timeout=30)
            train = set((output / "train.txt").read_text(encoding="utf-8").splitlines())
            validation = set((output / "validation.txt").read_text(encoding="utf-8").splitlines())
            manifest = json.loads((output / "manifest.json").read_text(encoding="utf-8"))
            self.assertTrue(train and validation)
            self.assertFalse(train & validation)
            self.assertTrue(manifest["document_split"])
            self.assertTrue(manifest["train_sha256"])


if __name__ == "__main__":
    unittest.main()
