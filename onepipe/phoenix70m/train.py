import argparse,json
from pathlib import Path
import torch
from torch.utils.data import IterableDataset,DataLoader
from tokenizers import Tokenizer
from .config import PhoenixConfig
from .model import PhoenixForCausalLM
from .data import iter_common_corpus,stable_validation_record
class PackedText(IterableDataset):
    def __init__(self,tokenizer_path,seq_len,max_docs=None): self.tokenizer_path=tokenizer_path; self.seq_len=seq_len; self.max_docs=max_docs
    def __iter__(self):
        tok=Tokenizer.from_file(self.tokenizer_path); buffer=[]; n=0; eos=tok.token_to_id("[EOS]") or 0
        for row in iter_common_corpus(limit=self.max_docs):
            if stable_validation_record(row): continue
            buffer.extend(tok.encode(row["text"]).ids+[eos]); n+=1
            while len(buffer)>=self.seq_len+1:
                chunk=buffer[:self.seq_len+1]; buffer=buffer[self.seq_len:]; yield torch.tensor(chunk,dtype=torch.long)
            if self.max_docs and n>=self.max_docs: break
def main():
    p=argparse.ArgumentParser(); p.add_argument("--tokenizer",default="artifacts/tokenizer.json"); p.add_argument("--output",default="artifacts/phoenix-70m.pt"); p.add_argument("--steps",type=int,default=1000); p.add_argument("--batch-size",type=int,default=4); p.add_argument("--seq-len",type=int,default=512); p.add_argument("--lr",type=float,default=3e-4); p.add_argument("--max-docs",type=int); p.add_argument("--device",default="cuda" if torch.cuda.is_available() else "cpu"); a=p.parse_args()
    cfg=PhoenixConfig(max_seq_len=a.seq_len); model=PhoenixForCausalLM(cfg).to(a.device); print(json.dumps({"model":cfg.model_name,"parameters":model.parameter_count(),"device":a.device}))
    loader=iter(DataLoader(PackedText(a.tokenizer,a.seq_len,a.max_docs),batch_size=a.batch_size)); opt=torch.optim.AdamW(model.parameters(),lr=a.lr,betas=(.9,.95),weight_decay=.1); model.train()
    for step in range(1,a.steps+1):
        batch=next(loader).to(a.device); opt.zero_grad(set_to_none=True)
        with torch.autocast(device_type="cuda",dtype=torch.bfloat16 if torch.cuda.is_bf16_supported() else torch.float16,enabled=a.device.startswith("cuda")): loss=model(batch[:,:-1],labels=batch)["loss"]
        if not torch.isfinite(loss): raise RuntimeError("non-finite loss at step "+str(step))
        loss.backward(); torch.nn.utils.clip_grad_norm_(model.parameters(),1.); opt.step()
        if step%25==0: print("step",step,"loss",round(loss.item(),4))
        if step%250==0: Path(a.output).parent.mkdir(parents=True,exist_ok=True); torch.save({"model":model.state_dict(),"config":cfg.__dict__,"step":step,"loss":loss.item()},a.output)
    Path(a.output).parent.mkdir(parents=True,exist_ok=True); torch.save({"model":model.state_dict(),"config":cfg.__dict__,"step":a.steps},a.output)
if __name__=="__main__": main()
