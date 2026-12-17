"""Train a one-block, last-position causal Transformer. See docs/tiny.md."""
import array
import bz2
import hashlib
import re
import struct
import sys
import unicodedata

import numpy as np
import torch
from torch import nn
from import_tatoeba import ROOT, SOURCE, HASHES, LETTERS, SKIP, FRAGMENTS

D, WINDOW = 32, 6
torch.set_num_threads(4)


def samples(lang, vocab):
    vi = lang == "vi"
    locale = "vie" if vi else "eng"
    path = SOURCE / (locale + ".tsv.bz2")
    if hashlib.sha256(path.read_bytes()).hexdigest() != HASHES[locale]:
        raise ValueError("Check source snapshot")
    rows = array.array("H")
    evaluation = []
    with bz2.open(path, "rt", encoding="utf8") as stream:
        for line in stream:
            idx, code, text, owner, *_ = line.rstrip("\n").split("\t")
            if code != locale or owner in ("", "\\N") or len(text) > 240:
                continue
            number = int(idx)
            test = number % 20 == 0
            if not vi and (number % 600 if test else number % 3):
                continue
            for chunk in re.split(r"[^\w\s]+", unicodedata.normalize("NFC", text.lower())):
                history = []
                for word in chunk.split():
                    if (len(word) > (8 if vi else 22) or not LETTERS.fullmatch(word)
                            or word in SKIP or (not vi and (not word.isascii() or word in FRAGMENTS))
                            or (len(word) == 1 and not vi and word not in ("i", "a"))):
                        history.clear()
                        continue
                    if history:
                        if test:
                            evaluation.append(" ".join(history) + "\t" + word + "\n")
                        else:
                            rows.extend([0] * (WINDOW - len(history)))
                            rows.extend(history)
                            rows.append(vocab.get(word, 1))
                    history.append(word if test else vocab.get(word, 1))
                    if len(history) > WINDOW:
                        history.pop(0)
    if vi:
        # Project-authored chat turns, independent of the Tatoeba split.
        for turn in (ROOT / "vi.chat").read_text(encoding="utf8").splitlines():
            ids = [vocab.get(word, 1) for word in turn.split()]
            for i in range(1, len(ids)):
                if ids[i] != 1:
                    rows.extend(([0] * WINDOW + ids[:i + 1])[-WINDOW - 1:] * 8)
    (SOURCE / (lang + ".long")).write_text("".join(evaluation), encoding="utf8")
    return torch.from_numpy(np.frombuffer(rows, dtype=np.uint16).reshape(-1, WINDOW + 1)).long()


class Tiny(nn.Module):
    def __init__(self, size):
        super().__init__()
        self.tokens = nn.Embedding(size, D, padding_idx=0)
        self.pos = nn.Parameter(torch.randn(WINDOW, D) * 0.1)
        self.query, self.key, self.value, self.output = [nn.Linear(D, D, bias=False) for _ in range(4)]
        self.ff1 = nn.Linear(D, D * 2, bias=False)
        self.ff2 = nn.Linear(D * 2, D, bias=False)
        self.norm = nn.LayerNorm(D, elementwise_affine=False)
        self.head = nn.Linear(D, size)

    def forward(self, ids):
        x = self.tokens(ids) + self.pos
        last = x[:, -1]
        logits = (self.key(x) * self.query(last)[:, None]).sum(-1) / D**0.5
        weights = logits.masked_fill(ids == 0, -1e9).softmax(-1)
        attn = (self.value(x) * weights[:, :, None]).sum(1)
        h = self.norm(last + self.output(attn))
        return self.head(self.norm(h + self.ff2(self.ff1(h).relu())))

    @torch.no_grad()
    def export(self, lang, words):
        buf = bytearray(b"KVT1" + struct.pack("<H", len(words) + 2))
        buf.extend(("\n".join(words) + "\n").encode())
        for w in [self.tokens.weight, self.pos, self.query.weight, self.key.weight,
                  self.value.weight, self.output.weight, self.ff1.weight, self.ff2.weight,
                  self.head.weight, self.head.bias]:
            scale = w.abs().max().item() / 127
            buf.extend(struct.pack("<f", scale))
            buf.extend((w / scale).round().clamp(-127, 127).to(torch.int8).numpy().tobytes())
        (ROOT / (lang + ".kvt")).write_bytes(buf)


def train(lang):
    torch.manual_seed(297)
    freqs = {}
    for line in (ROOT / (lang + ".counts")).read_text(encoding="utf8").splitlines():
        term, n = line.split("\t")
        if " " not in term:
            freqs[term] = int(n)
    vi = lang == "vi"
    words = sorted(freqs, key=freqs.get, reverse=True)[:1022 if vi else 1534]
    data = samples(lang, {w: i + 2 for i, w in enumerate(words)})
    print(lang, len(data), "training windows")
    model = Tiny(len(words) + 2)
    opt = torch.optim.AdamW(model.parameters(), lr=0.006)
    epochs = 14 if vi else 3
    for epoch in range(epochs):
        if epoch == epochs - 1:
            opt.param_groups[0]["lr"] = 0.0015
        total = 0
        for idx in torch.randperm(len(data)).split(1024):
            batch = data[idx]
            loss = nn.functional.cross_entropy(model(batch[:, :-1]), batch[:, -1])
            opt.zero_grad(set_to_none=True)
            loss.backward()
            opt.step()
            total += loss.item() * len(idx)
        print(lang, epoch + 1, round(total / len(data), 4))
    model.export(lang, words)


if __name__ == "__main__":
    for tag in sys.argv[2:] or ["vi", "en"]:
        train(tag)
