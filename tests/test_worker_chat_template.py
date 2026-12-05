import unittest

from worker.main import build_chat_prompt


class WorkerChatTemplateTests(unittest.TestCase):
    def test_inference_uses_the_instruction_tuning_template(self):
        self.assertEqual(
            build_chat_prompt("  O que é uma variável?  "),
            "Usuário: O que é uma variável?\nNoblim: ",
        )


if __name__ == "__main__":
    unittest.main()
