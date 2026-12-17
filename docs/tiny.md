# Offline next-word prediction

[VI overview](m09-language-model.md) · [English overview](m09-language-model.en.md)

## Runtime

Each language has one causal attention block. It takes up to six NFC lowercase words (space-delimited syllables in Vietnamese), with a 64 UTF-16 unit input limit in Android. The model uses a learned position table, a 32-dimensional embedding, one attention head, two residual connections, layer normalization and a 64-unit ReLU feed-forward layer. Only the final query is needed. Rust projects it through the transposed key matrix and applies the value projection after weighted pooling. The PyTorch training implementation uses the equivalent explicit attention computation.

The KVT1 files contain a vocabulary, signed INT8 weights and per-tensor scales. Shared projections expand to float at load time. Embedding and output rows stay quantized until used. English has 1,536 IDs including pad and unknown (118,272 bytes), Vietnamese 1,024 IDs (81,035 bytes). English ships with the base app, Vietnamese with the optional pack. No training runtime or model service is needed on Android.

The n-gram model supplies a shortlist. Trigram counts have priority. With at least two tokens and a known last token, attention adjusts the bigram ranking using a clipped logit corrected for word frequency. If fewer than three options remain, the classifier considers 128 frequent words. Single-token contexts use the ordinary dictionary. Missing or malformed weights leave the n-gram path available. The IME reuses the previous shortlist for prefix matching, avoiding attention per letter. Compact follower lists and an index only for accent aliases avoid duplicating the main vocabulary.

## Personalization

**Learn typed words** is opt-in. Confirmed words from ordinary editors are checked against the active dictionary. Tapping a suggestion also confirms it. A previous word must match the IME's last confirmed word in the same language and editor. After two occurrences, the most frequent matching pair is promoted, with recency breaking ties. The base network stays fixed. Each language retains 128 pairs at most, evicting the least recently used and saturating counts at 15. Writes are batched until five seconds of inactivity or the end of an input session. The previous word is represented by the first 128 bits of SHA-256. This is a lookup key, not encryption. Dictionary words and counts are sensitive local data. Clear learned words or turn learning off to delete both languages' profiles and learned words.

## Comparison with 5019f25

Release Rust, Intel i7-10700K under Ubuntu WSL, three fresh processes per revision, two passes per process, median of each metric. The models stay resident together. The same eligible Tatoeba positions are used in both revisions. The old version sees the last two tokens and the new version up to six. These examples were excluded from fitting weights and counts but used during ranking development, so this is a regression benchmark, not an independent estimate for messaging. No personal history was supplied. Similar sentences may occur across partitions.

| Metric | 5019f25 | Tiny + optimized retrieval |
| --- | ---: | ---: |
| VI top 1 / 12,128 | 2,989 | 3,008 |
| VI top 3 / 12,128 | 4,653 | 4,697 |
| EN top 1 / 18,033 | 4,048 | 4,098 |
| EN top 3 / 18,033 | 6,548 | 6,674 |
| VI completion after first character, top 2 / 9,276 | 4,208 | 4,245 |
| EN completion after first character, top 2 / 13,968 | 4,961 | 5,014 |
| VI next word p95 | 52.3 µs | 13.2 µs |
| EN next word p95 | 56.6 µs | 14.4 µs |
| VI prefix p95 | 46.7 µs | 3.2 µs |
| EN prefix p95 | 96.6 µs | 3.0 µs |
| RSS immediately after model load | 40,804 KiB | 23,040 KiB |
| Combined model load | 117.5 ms | 112.1 ms |
| CPU time for both passes | 6.52 s | 0.84 s |

Each process evaluates 60,322 next-word calls and 165,460 completions (up to the first three characters per target). CPU time is the sum of process user and system ticks at 100 Hz over the timed loops. RSS is read before loading evaluation prompts. The comparison measures the combined changes including indexing and caching. It excludes Android UI, JNI, haptics, personal storage and rendering. CPU time is a proxy for work and cannot establish battery life or energy use. [Raw measurements](tiny-benchmark.txt).

## Reproduction

Use the detailed exports and checksums in the [source notes](m09-language-model.en.md). The snapshots may no longer be at the rolling download URLs. Keep exports and prompts outside the repository. The committed weights run without retraining. Training used CPU PyTorch 2.16.0 and NumPy 2.5.5 with seed 297 on Python 3.14. Training uses 224,937 Vietnamese windows over 14 epochs and 3,435,007 English windows over three epochs. English training subsamples sentence IDs divisible by three. Both exclude IDs divisible by 20. The evaluation partition follows the earlier benchmark. Re-training can produce small numerical differences across machines.

Run the following from the repository root in Linux with the training dependencies available. The training step overwrites KVT1 files. Keep a separate checkout for reproduction. The two exports should be named `vie.tsv.bz2` and `eng.tsv.bz2` inside `$DATA`.

```sh
python3 -B core/data/train_tiny.py "$DATA"
cargo test --locked --workspace
WORK=$(mktemp -d)
mkdir "$WORK/base" "$WORK/tiny"
git archive 5019f25 | tar -x -C "$WORK/base"
git archive HEAD | tar -x -C "$WORK/tiny"
for revision in base tiny; do
  (cd "$WORK/$revision" &&
   cargo build --locked --release -p kivboard-core &&
   rustc --edition=2024 -O -L dependency=target/release/deps \
     --extern kivboard_core=target/release/libkivboard_core.rlib \
     --cfg "$revision" "$WORK/tiny/tools/bench.rs" -o bench)
done
for revision in base tiny tiny base base tiny; do
  (cd "$WORK/$revision" && ./bench "$DATA" 2)
done
```
