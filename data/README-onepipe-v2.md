# Onepipe V2 data requirements

The existing 23 KB corpus is a pipeline smoke test, not a foundation for a general assistant. Do not inflate it with duplicated, synthetic filler.

## Accepted source material

Use material with documented permission or a license that permits model training. Keep source URLs, license names, access dates, and any required attribution in a separate provenance manifest. Exclude personal data, secrets, private conversations, copyrighted books/articles without permission, and benchmark answers that will later be used for evaluation.

## Recommended corpus structure

- train.txt: large, clean Portuguese documents separated by blank lines.
- validation.txt: independent documents from different sources or held-out source groups.
- manifest.json: source, license, URL, retrieval date, SHA-256, byte count, and filtering notes.

For an early small-model experiment, aim for tens of megabytes of varied, licensed text rather than dozens of kilobytes. More data is not automatically better; provenance, diversity, deduplication, and held-out evaluation matter.

## Instruction data

Use JSONL with exactly prompt and response string fields. Keep validation examples authored separately and do not reuse training prompts/responses. Cover factual explanation, step-by-step tasks, uncertainty, refusals, math, coding, and Portuguese conversation. Review every example.

## Important

A larger context window or tokenizer does not create knowledge. Model quality depends on the quantity and quality of training data, training compute, objective, and evaluation. The V2 scripts start from random weights and do not import pretrained models.
