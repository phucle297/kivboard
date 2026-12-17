"""Rebuild offline dictionaries from Tatoeba detailed exports (2026-12-12).

Run python3 core/data/import_tatoeba.py DIRECTORY with vie.tsv.bz2 and eng.tsv.bz2.
Optional --eval writes held-out prompts to DIRECTORY, never to the Android app.
"""
import bz2
import hashlib
import re
import sys
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SOURCE = Path(sys.argv[1]) if len(sys.argv) > 1 else None
HASHES = {
    "vie": "fe7baa395aac3c5930e5d8afa7f05790e6e647af3edc2acc84e75ec3b49e6563",
    "eng": "e6e5569bfd078aed816ad7670333e4241b59373014a39783a347d232e7b4d7f3",
}
# Skip stock names, contraction fragments and common objectionable completions.
SKIP = set("tom mary boston john smith alice bobby fuck fucking shit sex porn bitch asshole damn stupid idiot kill killed murder suicide rape stupidest".split())
FRAGMENTS = set("s t ve ll aren isn doesn wouldn don hasn couldn shouldn didn won weren wasn re".split())
LETTERS = re.compile(r"[a-zàáảãạăằắẳẵặâầấẩẫậđèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵ]+")
credits = [
    "KivBoard — Tatoeba sentence statistics, 2026-12-12",
    "https://tatoeba.org/en/downloads",
    "CC BY 2.0 FR https://creativecommons.org/licenses/by/2.0/fr/",
    "Text normalized, filtered and aggregated into one-, two- and three-token counts.",
    "Contributors to the selected source sentences, by export:",
]

def build(lang):
    vi = lang == "vie"
    tag = "vi" if vi else "en"
    path = SOURCE / (lang + ".tsv.bz2")
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    if digest != HASHES[lang]:
        raise ValueError("Unexpected snapshot: " + digest)
    credits.extend(["", f"https://downloads.tatoeba.org/exports/per_language/{lang}/{lang}_sentences_detailed.tsv.bz2", digest])
    names = set()
    words, pairs, triples = Counter(), Counter(), Counter()
    examples = []
    rows = 0
    with bz2.open(path, "rt", encoding="utf8") as stream:
        for line in stream:
            idx, locale, text, author, *_ = line.rstrip("\n").split("\t")
            if locale != lang or author in ("", "\\N") or len(text) > 240:
                continue
            test = int(idx) % 20 == 0
            if test and not vi and int(idx) % 600:
                continue
            if not test:
                rows += 1
                names.add(author)
            sentence = unicodedata.normalize("NFC", text.lower())
            for chunk in re.split(r"[^\w\s]+", sentence):
                prev = older = None
                for word in chunk.split():
                    if (len(word) > (8 if vi else 22) or not LETTERS.fullmatch(word)
                            or word in SKIP or (not vi and (not word.isascii() or word in FRAGMENTS))
                            or (len(word) == 1 and not vi and word not in ("i", "a"))):
                        older = prev = None
                        continue
                    if test:
                        if prev:
                            examples.append(f"{older or ''} {prev}\t{word}\n")
                    else:
                        words[word] += 1
                        if prev:
                            pairs[prev, word] += 1
                        if older:
                            triples[older + " " + prev, word] += 1
                    older, prev = prev, word
    credits.extend(sorted(names))
    # Avoid noisy singletons and keep the mobile vocabulary bounded.
    vocab = {w: n for w, n in words.most_common(30000) if n >= (2 if vi else 5)}
    with (ROOT / (tag + ".counts")).open("w", encoding="utf8", newline="\n") as out:
        for w, count in sorted(vocab.items()):
            out.write(f"{w}\t{count}\n")
        print(lang, rows, "training sentences", len(vocab), "words", len(names), "authors")
        for data, limit, per in ((pairs, 45000, 12), (triples, 40000, 5)):
            kept = defaultdict(int)
            sum_kept = 0
            for (key, word), count in data.most_common(limit * 3):
                if sum_kept >= limit:
                    break
                if count < (2 if vi else 5):
                    break
                if kept[key] >= per or word not in vocab or any(w not in vocab for w in key.split()):
                    continue
                kept[key] += 1
                sum_kept += 1
                out.write(f"{key} {word}\t{count}\n")
            print(sum(kept.values()), "transitions")
    if "--eval" in sys.argv:
        (SOURCE / (tag + ".eval")).write_text("".join(examples), encoding="utf8")

if __name__ == "__main__":
    for language in HASHES:
        build(language)
    (ROOT.parents[1] / "android/app/src/main/assets/tatoeba.txt").write_text(
        "\n".join(credits) + "\n", encoding="utf8", newline="\n")
