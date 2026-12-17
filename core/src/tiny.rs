//! Single-head causal attention for the final position of a six-token window.
//! KVT1 stores per-tensor signed INT8 weights. Only shared projections are
//! expanded at load time. Embedding and classifier rows stay quantized.
use std::collections::HashMap;

const D: usize = 32;
const N: usize = 6;
type Row = [f32; D];

struct Table {
    scale: f32,
    data: Box<[u8]>,
}

impl Table {
    fn read(bytes: &mut &[u8], size: usize) -> Option<Self> {
        let scale = f32::from_le_bytes(bytes.split_off(..4)?.try_into().ok()?);
        if !scale.is_finite() || !(1e-10..=1.).contains(&scale) {
            return None;
        }
        Some(Self {
            scale,
            data: bytes.split_off(..size)?.into(),
        })
    }

    fn floats(self) -> Box<[f32]> {
        self.data
            .iter()
            .map(|&b| b as i8 as f32 * self.scale)
            .collect()
    }

    fn row(&self, i: usize) -> Row {
        std::array::from_fn(|j| self.data[i * D + j] as i8 as f32 * self.scale)
    }
}

pub struct Tiny {
    ids: HashMap<Box<str>, usize>,
    frequent: Vec<Box<str>>,
    tokens: Table,
    positions: Box<[f32]>,
    q: Box<[f32]>,
    k: Box<[f32]>,
    v: Box<[f32]>,
    out: Box<[f32]>,
    up: Box<[f32]>,
    down: Box<[f32]>,
    head: Table,
    bias: Box<[f32]>,
}

fn dot(a: &[f32], b: &[f32]) -> f32 {
    // Independent accumulators let LLVM vectorize on both ARM64 and x86.
    let mut lanes = [0.; 8];
    for (x, y) in a.chunks_exact(8).zip(b.chunks_exact(8)) {
        for j in 0..8 {
            lanes[j] += x[j] * y[j];
        }
    }
    lanes.into_iter().sum()
}

fn project<const M: usize>(matrix: &[f32], x: &[f32]) -> [f32; M] {
    std::array::from_fn(|i| dot(&matrix[i * x.len()..(i + 1) * x.len()], x))
}

fn residual(mut x: Row, y: Row) -> Row {
    for i in 0..D {
        x[i] += y[i];
    }
    let mean = x.iter().sum::<f32>() / D as f32;
    let centered = x.map(|n| n - mean);
    let scale = (dot(&centered, &centered) / D as f32 + 1e-5).sqrt().recip();
    centered.map(|n| n * scale)
}

impl Tiny {
    pub fn load(mut bytes: &[u8]) -> Option<Self> {
        if bytes.split_off(..4)? != b"KVT1" {
            return None;
        }
        let size = u16::from_le_bytes(bytes.split_off(..2)?.try_into().ok()?) as usize;
        if !(3..=4096).contains(&size) {
            return None;
        }
        let mut ids: HashMap<Box<str>, usize> = HashMap::with_capacity(size);
        for i in 2..size {
            let end = bytes.iter().take(96).position(|&b| b == b'\n')?;
            let word = std::str::from_utf8(bytes.split_off(..end)?).ok()?;
            bytes = &bytes[1..];
            if word.is_empty() || ids.insert(word.into(), i).is_some() {
                return None;
            }
        }
        let mut frequent = vec![Box::<str>::default(); 128.min(size - 2)];
        for (word, &id) in &ids {
            if let Some(slot) = frequent.get_mut(id - 2) {
                *slot = word.clone();
            }
        }
        let mut read = |n| Table::read(&mut bytes, n);
        let net = Self {
            ids,
            frequent,
            tokens: read(size * D)?,
            positions: read(N * D)?.floats(),
            q: read(D * D)?.floats(),
            k: read(D * D)?.floats(),
            v: read(D * D)?.floats(),
            out: read(D * D)?.floats(),
            up: read(D * D * 2)?.floats(),
            down: read(D * D * 2)?.floats(),
            head: read(size * D)?,
            bias: read(size)?.floats(),
        };
        bytes.is_empty().then_some(net)
    }

    pub(crate) fn encode(&self, context: &str) -> Row {
        let mut x = [[0.; D]; N];
        let mut start = N;
        for token in context.split_whitespace().rev().take(N) {
            start -= 1;
            let i = self.ids.get(token).copied().unwrap_or(1);
            let embedding = self.tokens.row(i);
            x[start] = std::array::from_fn(|j| embedding[j] + self.positions[start * D + j]);
        }
        let last = x[N - 1];
        let query: Row = project(&self.q, &last);
        // Project the query through K^T once and the weighted sum through V once.
        let mut qk = [0.; D];
        for (q, row) in query.iter().zip(self.k.chunks_exact(D)) {
            for j in 0..D {
                qk[j] += q * row[j];
            }
        }
        let mut weights = [0.; N];
        let mut max = f32::NEG_INFINITY;
        for i in start..N {
            weights[i] = dot(&qk, &x[i]) / (D as f32).sqrt();
            max = max.max(weights[i]);
        }
        let mut sum = 0.;
        let mut avg = [0.; D];
        for i in start..N {
            let w = (weights[i] - max).exp();
            sum += w;
            for j in 0..D {
                avg[j] += w * x[i][j];
            }
        }
        let v: Row = project(&self.v, &avg.map(|n| n / sum));
        let h = residual(last, project(&self.out, &v));
        let up = project::<64>(&self.up, &h).map(|v| v.max(0.));
        residual(h, project(&self.down, &up))
    }

    pub(crate) fn knows(&self, token: &str) -> bool {
        self.ids.contains_key(token)
    }

    pub(crate) fn logit(&self, hidden: &Row, word: &str) -> Option<f32> {
        let i = *self.ids.get(word)?;
        Some(dot(hidden, &self.head.row(i)) + self.bias[i])
    }

    pub(crate) fn fill<'a>(&'a self, hidden: &Row, results: &mut Vec<&'a str>) {
        let mut best = [("", f32::NEG_INFINITY); 3];
        for (index, word) in self.frequent.iter().enumerate() {
            let i = index + 2;
            let score = dot(hidden, &self.head.row(i)) + self.bias[i];
            if score <= best[2].1 || results.contains(&word.as_ref()) {
                continue;
            }
            let mut item = (word.as_ref(), score);
            for slot in &mut best {
                if item.1 > slot.1 {
                    std::mem::swap(slot, &mut item);
                }
            }
        }
        for (w, _) in best {
            if results.len() == 3 || w.is_empty() {
                break;
            }
            results.push(w);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn matches_pytorch_on_dequantized_weights() {
        for (bytes, context, target, expected) in [
            (
                include_bytes!("../data/vi.kvt").as_slice(),
                "tôi đang học",
                "tiếng",
                6.958688,
            ),
            (
                include_bytes!("../data/en.kvt").as_slice(),
                "would you like",
                "to",
                7.612147,
            ),
        ] {
            let net = Tiny::load(bytes).unwrap();
            let score = net.logit(&net.encode(context), target).unwrap();
            assert!((score - expected).abs() < 0.0001, "{context} {score}");
            assert!(Tiny::load(&bytes[..bytes.len() - 1]).is_none());
            assert!(Tiny::load(&bytes[..10]).is_none());
            assert_eq!(net.encode("a b c d e f"), net.encode("ignored a b c d e f"));
        }
    }
}
