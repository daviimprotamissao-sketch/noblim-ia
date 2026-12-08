import hashlib
from datasets import load_dataset
COMMON_CORPUS_ID="PleIAs/common_corpus"
def iter_common_corpus(split="train",streaming=True,language=None,license_allowlist=None,limit=None):
    ds=load_dataset(COMMON_CORPUS_ID,split=split,streaming=streaming); count=0
    for row in ds:
        text=row.get("text")
        if not isinstance(text,str) or len(text.strip())<80: continue
        if language and row.get("language") not in language: continue
        if license_allowlist and row.get("license") not in license_allowlist: continue
        yield {"text":text.strip(),"identifier":row.get("identifier"),"language":row.get("language"),"license":row.get("license"),"collection":row.get("collection")}
        count+=1
        if limit is not None and count>=limit: break
def stable_validation_record(row,modulus=100):
    key=str(row.get("identifier") or row.get("text","")[:512]).encode("utf-8")
    return int(hashlib.sha256(key).hexdigest()[:8],16)%modulus==0
