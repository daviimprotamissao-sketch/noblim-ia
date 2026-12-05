import unittest

from onepipe.data import split_index


class CorpusSplitTests(unittest.TestCase):
    def test_train_and_validation_are_both_large_enough(self):
        boundary = split_index(1000, 128)
        self.assertGreater(boundary, 129)
        self.assertGreater(1000 - boundary, 129)

    def test_small_corpus_gets_balanced_minimum_without_overlap(self):
        boundary = split_index(260, 128)
        self.assertEqual(boundary, 130)
        self.assertEqual(260 - boundary, 130)

    def test_rejects_corpus_that_cannot_be_split_safely(self):
        with self.assertRaises(ValueError):
            split_index(259, 128)

    def test_rejects_invalid_fraction(self):
        with self.assertRaises(ValueError):
            split_index(1000, 128, 1.0)


if __name__ == "__main__":
    unittest.main()
