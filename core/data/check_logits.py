"""Regenerate reference logits for the Rust inference test."""
import struct
import torch

from train_tiny import ROOT, Tiny, WINDOW


@torch.no_grad()
def check(lang, context, target):
    with (ROOT / (lang + ".kvt")).open("rb") as stream:
        assert stream.read(4) == b"KVT1"
        size, = struct.unpack("<H", stream.read(2))
        vocab = {stream.readline().decode().strip(): i for i in range(2, size)}
        net = Tiny(size)
        for param in (net.tokens.weight, net.pos, net.query.weight, net.key.weight,
                      net.value.weight, net.output.weight, net.ff1.weight, net.ff2.weight,
                      net.head.weight, net.head.bias):
            scale, = struct.unpack("<f", stream.read(4))
            values = torch.frombuffer(bytearray(stream.read(param.numel())), dtype=torch.int8)
            param.copy_(values.reshape_as(param) * scale)
        assert not stream.read()
    ids = [vocab.get(w, 1) for w in context.split()]
    logits = net(torch.tensor([([0] * WINDOW + ids)[-WINDOW:]]))
    print(lang, logits[0, vocab[target]].item())


check("vi", "tôi đang học", "tiếng")
check("en", "would you like", "to")
