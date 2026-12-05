# Onepipe

Onepipe is Noblim's independently implemented language-model research track.
It starts from random weights and does not download or wrap Qwen, Llama, GPT,
Claude, Gemini, or another pretrained model.

## What is implemented

- Reversible UTF-8 byte tokenizer (baseline, not production multilingual BPE).
- Small decoder-only Transformer implemented with PyTorch.
- Local corpus preparation with normalization, exact deduplication,
  deterministic paragraph-level train/validation split and SHA-256 manifest.
- Reproducible training with AdamW, warmup/cosine learning-rate schedule,
  gradient accumulation, gradient clipping, deterministic held-out evaluation,
  atomic checkpoints and guarded resume.
- Checkpoint sampling and deterministic held-out next-byte loss/perplexity.

This is a train-from-random-initialization research prototype, **not a capable
assistant yet**. Training loss alone does not establish instruction following,
factuality, coding ability, safety, or Portuguese quality.

## Phone-friendly GPU training\n\nA Google Colab notebook is provided at `notebooks/Onepipe_Training_Colab.ipynb`. Open it in Colab, select a GPU runtime, upload an authorized text corpus, train/evaluate Onepipe, and save the checkpoint to Google Drive. It uses this repository's own training scripts; it does not fetch pretrained model weights.\n\n## Prepare data

Use only datasets you are legally authorized to process. Verify license,
provenance, consent, privacy, and absence of secrets/private conversations.
The tool cannot make those legal or privacy judgments for you.

Each non-empty paragraph separated by a blank line is treated as one document.
Exact normalized duplicates are removed before documents are split, reducing
direct train/validation leakage.

```bash
python -m onepipe.prepare_corpus \
  --input ./authorized-text-corpus \
  --output-dir ./prepared-corpus \
  --validation-fraction 0.05 \
  --seed 42
```

This creates train.txt, validation.txt and manifest.json. Review the manifest
and source rights before training.

## Train from scratch

Python 3.11+ is recommended.

```bash
python -m venv .venv
. .venv/bin/activate
pip install -r requirements-train.txt
python -m onepipe.train \
  --data ./prepared-corpus/train.txt \
  --validation-data ./prepared-corpus/validation.txt \
  --steps 2000 --batch-size 16 --block-size 128 \
  --width 128 --layers 4 --heads 4 \
  --grad-accumulation-steps 1 \
  --output ./artifacts/onepipe.pt
```

Resume only with the same corpus and model configuration:

```bash
python -m onepipe.train --data ./prepared-corpus/train.txt \
  --validation-data ./prepared-corpus/validation.txt \
  --steps 4000 --resume ./artifacts/onepipe.pt \
  --output ./artifacts/onepipe.pt
```

## Instruction tuning (after pretraining)

Create JSONL files with one `prompt` and `response` string per line. Keep training and validation examples separate, and verify data rights and privacy before use. The trainer masks prompt tokens from the loss and optimizes response tokens only.

Example record:

    {"prompt":"Explique o que é uma variável em programação.","response":"Uma variável é um nome associado a um valor que pode ser usado e atualizado durante a execução."}

Run:

    python -m onepipe.instruct --base-checkpoint ./artifacts/onepipe.pt --data ./authorized-instructions/train.jsonl --validation-data ./authorized-instructions/validation.jsonl --steps 500 --batch-size 8 --output ./artifacts/onepipe-instruct.pt

This script is a training mechanism, not a trained instruction-following capability. It needs a substantial, diverse, reviewed dataset and independent evaluations.

## Evaluate held-out data

```bash
python -m onepipe.evaluate \
  --checkpoint ./artifacts/onepipe.pt \
  --data ./prepared-corpus/validation.txt
python -m onepipe.generate --checkpoint ./artifacts/onepipe.pt --prompt "Olá"
```

The evaluation script reports deterministic next-byte loss and perplexity.
Those are language-model diagnostics, not a benchmark of assistant usefulness.
A real assistant evaluation must separately test Portuguese instructions,
multi-turn consistency, tool-use correctness, code tasks, hallucination,
privacy and safety.

## Compute and stages

1. **Onepipe-Proto:** tiny CPU model for verifying training mechanics.
2. **Onepipe-Base:** larger tokenizer/model after corpus governance and GPU
   compute are ready.
3. **Onepipe-Instruct:** supervised instruction tuning plus safety/preference
   evaluation. Not implemented yet.
4. **Onepipe-Multimodal:** separate image/audio/video encoders and decoders.
   Not implemented yet.

Render Free is a lightweight API/control plane, not a GPU training or
meaningful foundation-model inference host. The repository does not include
a large training corpus or trained production checkpoint. Do not deploy a
smoke-test checkpoint as a user-facing assistant.
