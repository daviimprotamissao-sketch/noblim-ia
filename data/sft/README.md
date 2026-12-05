# Onepipe SFT starter dataset (pt-BR)

This is a small, original starter set for testing the response-only instruction-tuning pipeline.

- `instructions-train.jsonl`: 40 training examples.
- `instructions-validation.jsonl`: 10 separate validation examples.
- Each line is one JSON object with string fields `prompt` and `response`.
- The two files contain disjoint prompt/response pairs.
- Examples are concise because the current prototype uses a UTF-8 byte tokenizer and a short context window.

## Important limitations

This is a pipeline smoke-test dataset, not a broad knowledge corpus and not enough to create a capable general assistant. The examples are original and synthetic; they do not contain private user data or claim to reproduce the knowledge of ChatGPT, Claude, Gemini, Qwen, or any other model. Review and expand the data before serious training.

## Suggested first run

Use a short SFT run first (for example 100 optimizer steps, batch size 2, learning rate 1e-5) and compare training and validation response loss. Watch for validation loss rising while training loss falls; that can indicate overfitting. Keep the base checkpoint unchanged.
