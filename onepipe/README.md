# Onepipe

Onepipe is the Noblim project's independently implemented language-model research track. It does **not** download or wrap Qwen, Llama, GPT, Claude, Gemini, or another pretrained model.

## What exists in this first milestone

- A byte-level UTF-8 tokenizer (simple, reversible baseline).
- A small decoder-only Transformer language model implemented with PyTorch.
- A training loop that learns from a local plain-text corpus.
- Checkpoint metadata, validation loss, and a sampling command.
- Tiny CPU configuration for smoke tests and experiments.

This is a train-from-random-initialization research baseline, **not a capable assistant yet**. A useful foundation model requires a large, legally usable corpus, substantial accelerator time, careful evaluation, safety work, and repeated training runs. A small Render Free web service cannot perform that training.

## Train locally or on a GPU machine

Python 3.11+ is recommended.

```bash
python -m venv .venv
. .venv/bin/activate
pip install -r requirements-train.txt
python -m onepipe.train --data path/to/your_owned_corpus.txt --steps 2000
python -m onepipe.generate --checkpoint artifacts/onepipe.pt --prompt "Olá"
```

Use only text you have rights to process. Do not place secrets, personal data, or private user conversations in training corpora without an appropriate lawful basis and explicit consent.

## Model stages

1. **Onepipe-Proto:** tiny random-initialized model for validating the training pipeline.
2. **Onepipe-Base:** larger tokenizer/model configuration after data governance and compute are ready.
3. **Onepipe-Instruct:** supervised instruction tuning and preference/safety evaluation.
4. **Onepipe-Multimodal:** separately trained or integrated encoders/decoders for image, audio and video. This repository does not claim those capabilities exist yet.

## Important

- The tokenizer is byte-level, not a production multilingual tokenizer.
- The default model is deliberately tiny and CPU-testable.
- Checkpoints are experimental artifacts and are not production-ready.
- Render Free hosts the lightweight API/control plane only. Model training and meaningful inference need a separate compute target.
