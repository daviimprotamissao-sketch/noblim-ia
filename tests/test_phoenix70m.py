import torch
from onepipe.phoenix70m import PhoenixConfig,PhoenixForCausalLM
def tiny(): return PhoenixConfig(vocab_size=512,max_seq_len=32,d_model=64,n_layers=2,n_heads=4,ffn_dim=128)
def test_forward_loss():
    m=PhoenixForCausalLM(tiny()); x=torch.randint(0,512,(2,16)); o=m(x,labels=x); assert o["logits"].shape==(2,16,512); assert torch.isfinite(o["loss"])
def test_optimizer_step():
    m=PhoenixForCausalLM(tiny()); x=torch.randint(0,512,(2,16)); before=m.token_embedding.weight.detach().clone(); m(x,labels=x)["loss"].backward(); torch.optim.AdamW(m.parameters(),lr=1e-3).step(); assert not torch.equal(before,m.token_embedding.weight.detach())
def test_generation():
    m=PhoenixForCausalLM(tiny()); x=torch.randint(0,512,(1,4)); assert m.generate(x,3,top_k=10).shape==(1,7)
def test_parameter_target():
    n=PhoenixForCausalLM().parameter_count(); assert 65_000_000<n<75_000_000,n
