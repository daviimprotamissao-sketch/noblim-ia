import torch
import torch.nn as nn
import torch.nn.functional as F
from .config import PhoenixConfig
class RMSNorm(nn.Module):
    def __init__(self,d,eps=1e-6): super().__init__(); self.weight=nn.Parameter(torch.ones(d)); self.eps=eps
    def forward(self,x): return x*torch.rsqrt(x.float().pow(2).mean(-1,keepdim=True)+self.eps).to(x.dtype)*self.weight
class RotaryEmbedding(nn.Module):
    def __init__(self,d,theta=10000.):
        super().__init__(); self.register_buffer("inv_freq",1.0/(theta**(torch.arange(0,d,2).float()/d)),persistent=False)
    def forward(self,x):
        pos=torch.arange(x.size(-2),device=x.device,dtype=self.inv_freq.dtype); f=torch.outer(pos,self.inv_freq); c,s=f.cos()[None,None],f.sin()[None,None]; a,b=x[...,0::2],x[...,1::2]
        return torch.stack((a*c-b*s,a*s+b*c),dim=-1).flatten(-2).to(x.dtype)
class Attention(nn.Module):
    def __init__(self,c):
        super().__init__(); self.h=c.n_heads; self.d=c.d_model//c.n_heads; self.qkv=nn.Linear(c.d_model,3*c.d_model,bias=False); self.out=nn.Linear(c.d_model,c.d_model,bias=False); self.rope=RotaryEmbedding(self.d,c.rope_theta); self.dropout=c.dropout
    def forward(self,x):
        b,t,c=x.shape; q,k,v=self.qkv(x).view(b,t,3,self.h,self.d).permute(2,0,3,1,4).unbind(0); q=self.rope(q); k=self.rope(k)
        y=F.scaled_dot_product_attention(q,k,v,dropout_p=self.dropout if self.training else 0.,is_causal=True)
        return self.out(y.transpose(1,2).contiguous().view(b,t,c))
class SwiGLU(nn.Module):
    def __init__(self,c): super().__init__(); self.g=nn.Linear(c.d_model,c.ffn_dim,bias=False); self.u=nn.Linear(c.d_model,c.ffn_dim,bias=False); self.d=nn.Linear(c.ffn_dim,c.d_model,bias=False)
    def forward(self,x): return self.d(F.silu(self.g(x))*self.u(x))
class Block(nn.Module):
    def __init__(self,c): super().__init__(); self.n1=RMSNorm(c.d_model); self.a=Attention(c); self.n2=RMSNorm(c.d_model); self.m=SwiGLU(c)
    def forward(self,x): x=x+self.a(self.n1(x)); return x+self.m(self.n2(x))
class PhoenixForCausalLM(nn.Module):
    def __init__(self,config=None):
        super().__init__(); self.config=(config or PhoenixConfig()).validate(); c=self.config; self.token_embedding=nn.Embedding(c.vocab_size,c.d_model); self.layers=nn.ModuleList([Block(c) for _ in range(c.n_layers)]); self.norm=RMSNorm(c.d_model); self.lm_head=nn.Linear(c.d_model,c.vocab_size,bias=False)
        if c.tie_embeddings: self.lm_head.weight=self.token_embedding.weight
        self.apply(self._init_weights)
    @staticmethod
    def _init_weights(m):
        if isinstance(m,nn.Linear): nn.init.normal_(m.weight,0.,0.02)
        elif isinstance(m,nn.Embedding): nn.init.normal_(m.weight,0.,0.02)
    def parameter_count(self): return sum(p.numel() for p in self.parameters() if p.requires_grad)
    def forward(self,input_ids,labels=None):
        if input_ids.ndim!=2: raise ValueError("input_ids must be [batch, sequence]")
        if input_ids.size(1)>self.config.max_seq_len: raise ValueError("sequence too long")
        x=self.token_embedding(input_ids)
        for layer in self.layers: x=layer(x)
        logits=self.lm_head(self.norm(x)); loss=None
        if labels is not None:\n            if labels.shape != input_ids.shape: raise ValueError("labels must have the same shape as input_ids")\n            loss=F.cross_entropy(logits.contiguous().view(-1,logits.size(-1)),labels.contiguous().view(-1),ignore_index=-100)
        return {"logits":logits,"loss":loss}
    @torch.no_grad()
    def generate(self,input_ids,max_new_tokens=64,temperature=.8,top_k=50):
        self.eval()
        for _ in range(max_new_tokens):
            logits=self(input_ids[:,-self.config.max_seq_len:])["logits"][:,-1,:].float()/max(temperature,1e-5)
            if top_k:
                vals,inds=torch.topk(logits,min(top_k,logits.size(-1))); filt=torch.full_like(logits,float("-inf")); filt.scatter_(1,inds,vals); logits=filt
            input_ids=torch.cat((input_ids,torch.multinomial(F.softmax(logits,dim=-1),1)),dim=1)
        return input_ids
