import argparse,os
from tokenizers import Tokenizer,models,trainers,pre_tokenizers,decoders,normalizers
from .data import iter_common_corpus
def main():
    p=argparse.ArgumentParser(); p.add_argument("--output",default="artifacts/tokenizer.json"); p.add_argument("--vocab-size",type=int,default=32000); p.add_argument("--max-docs",type=int,default=50000); a=p.parse_args()
    tok=Tokenizer(models.BPE(unk_token="[UNK]")); tok.normalizer=normalizers.NFC(); tok.pre_tokenizer=pre_tokenizers.ByteLevel(add_prefix_space=False); tok.decoder=decoders.ByteLevel()
    tr=trainers.BpeTrainer(vocab_size=a.vocab_size,special_tokens=["[PAD]","[UNK]","[BOS]","[EOS]"],initial_alphabet=pre_tokenizers.ByteLevel.alphabet())
    def batches():
        batch=[]
        for row in iter_common_corpus(limit=a.max_docs):
            batch.append(row["text"])
            if len(batch)>=256: yield batch; batch=[]
        if batch: yield batch
    tok.train_from_iterator(batches(),trainer=tr); os.makedirs(os.path.dirname(a.output) or ".",exist_ok=True); tok.save(a.output); print("vocab",tok.get_vocab_size())
if __name__=="__main__": main()
