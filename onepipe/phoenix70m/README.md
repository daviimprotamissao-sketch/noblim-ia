# Onepipe Phoenix 70M

Model ID: **noblim/onepipe-phoenix-70m**. Independently initialized decoder-only Transformer; no pretrained Qwen, Llama or other foundation-model weights.

## Initial corpus

PleIAs/common_corpus is accessed with Hugging Face Datasets streaming, so training does not download the entire dataset. Its card describes 2.27T tokens across books, government/legal material, science, code, web text and Wikidata. The currently visible dataset viewer may expose only a subset/configuration; verify streamed shard coverage before claiming the full corpus was consumed. Document identifier, language, license and collection metadata are retained.

## Architecture

10 Transformer blocks, width 640, 10 attention heads, SwiGLU width 1728, RoPE, RMSNorm, tied token embeddings and a 32k BPE vocabulary. Designed for approximately 70M trainable parameters; print the exact count with PhoenixForCausalLM().parameter_count().

## Train

Install requirements-phoenix.txt, then run: python -m onepipe.phoenix70m.train_tokenizer --max-docs 50000; followed by python -m onepipe.phoenix70m.train --steps 1000 --batch-size 4 --seq-len 512. Use the existing Noblim Colab T4 workflow. This short run is a smoke/initial training run, not proof of convergence or assistant capability. Measure throughput and validation loss before scaling.

## Tests

Run pytest -q tests/test_phoenix70m.py. Tests cover forward pass, finite loss, optimizer update, generation shape and parameter scale. Passing smoke tests do not establish language competence.
