# Onepipe multilingual starter corpus v1

This is an original, human-readable starter dataset authored for the Onepipe project. It covers Brazilian Portuguese, English, Spanish, French, German, and Italian.

## Files
- `multilingual-reasoning-train-v1.txt`: original multilingual prose for language modeling.
- `multilingual-reasoning-validation-v1.txt`: separate held-out prose.
- `../sft/multilingual-instructions-train-v1.jsonl`: instruction/response examples.
- `../sft/multilingual-instructions-validation-v1.jsonl`: held-out instruction examples.

## Scope and limitations
The material focuses on clear writing, grammar, calibrated uncertainty, reasoning methods, mathematics, software engineering, security, planning, and data quality. It is intentionally original and does not reproduce private model outputs, proprietary weights, private prompts, or copied books.

This is a starter set, not a large-scale multilingual pretraining corpus. It is suitable for testing the pipeline and providing a small amount of supervised signal. It cannot make a small randomly initialized model broadly intelligent, fluent in six languages, or factually reliable. Serious capability requires substantially more diverse, license-verified data, larger compute budgets, tokenizer coverage tests, and independent multilingual benchmarks.

## Data policy
The text is original project material and may be reused under CC0-1.0. Do not add scraped material unless provenance, license, privacy, and redistribution/training rights have been checked. Keep validation data out of gradient updates. Deduplicate at the document level before creating token windows.

## Quality checks
- UTF-8 text.
- SFT records are JSON Lines with `language`, `prompt`, and `response` string fields.
- Training and validation prompts are disjoint by construction.
- The validation examples are not intended for training.
