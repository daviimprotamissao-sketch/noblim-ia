"""Prepare a reproducible, document-level deduplicated UTF-8 corpus."""
import argparse
import hashlib
import json
import random
import re
from pathlib import Path


def normalize_document(value: str) -> str:
    return re.sub(r"\s+", " ", value.replace("\x00", "")).strip()


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def collect_documents(inputs: list[Path], min_chars: int):
    documents, seen, sources = [], set(), []
    skipped_short = 0
    for source in sorted(inputs):
        if not source.is_file() or source.suffix.lower() != ".txt":
            continue
        sources.append({"name": source.name, "sha256": sha256(source), "bytes": source.stat().st_size})
        for line in re.split(r"\n\s*\n", source.read_text(encoding="utf-8-sig")):
            document = normalize_document(line)
            if len(document) < min_chars:
                skipped_short += 1
                continue
            digest = hashlib.sha256(document.encode("utf-8")).hexdigest()
            if digest not in seen:
                seen.add(digest)
                documents.append(document)
    return documents, skipped_short, sources


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", required=True, help="a .txt file or directory containing .txt files")
    parser.add_argument("--output-dir", required=True)
    parser.add_argument("--validation-fraction", type=float, default=0.05)
    parser.add_argument("--min-chars", type=int, default=40)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()
    if not 0 < args.validation_fraction < 0.5 or args.min_chars < 1:
        parser.error("validation-fraction must be in (0, 0.5) and min-chars must be positive")
    source = Path(args.input).resolve()
    output = Path(args.output_dir).resolve()
    if source.is_dir():
        inputs = [item for item in source.rglob("*.txt") if output not in item.resolve().parents]
    else:
        inputs = [source]
    documents, skipped_short, sources = collect_documents(inputs, args.min_chars)
    if len(documents) < 2:
        parser.error("at least two unique documents are required")
    random.Random(args.seed).shuffle(documents)
    validation_count = max(1, int(len(documents) * args.validation_fraction))
    validation, training = documents[:validation_count], documents[validation_count:]
    output.mkdir(parents=True, exist_ok=True)
    train_path, validation_path = output / "train.txt", output / "validation.txt"
    train_path.write_text("\n".join(training) + "\n", encoding="utf-8")
    validation_path.write_text("\n".join(validation) + "\n", encoding="utf-8")
    manifest = {
        "format": "onepipe-corpus-manifest-v1", "seed": args.seed,
        "document_split": True, "exact_normalized_deduplication": True,
        "source_files": sources, "unique_documents": len(documents),
        "training_documents": len(training), "validation_documents": len(validation),
        "skipped_short_documents": skipped_short,
        "train_sha256": sha256(train_path), "validation_sha256": sha256(validation_path),
        "notice": "Operator must verify licenses, provenance, consent, and absence of secrets/private data.",
    }
    (output / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(manifest, ensure_ascii=False))


if __name__ == "__main__":
    main()
