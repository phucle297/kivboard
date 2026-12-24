use crate::layout::KeyBounds;
use crate::touch::{Point, relative_position};

/// Legacy single-offset learner retained as the benchmark baseline.
pub fn learn_bias(bias: f32, offset: Point) -> f32 {
    if offset.x.abs() <= 0.25 && offset.y.abs() <= 0.25 {
        (0.85 * bias + 0.15 * offset.x).clamp(-0.12, 0.12)
    } else {
        bias
    }
}

/// The matching legacy selection: shift only shared edges within a letter row.
pub fn adaptive_key(keys: &[KeyBounds], baseline: usize, point: Point, bias: f32) -> usize {
    let key = &keys[baseline];
    let offset = relative_position(key, point);
    if !(-0.5..0.5).contains(&offset.y) || !(-0.5..0.5).contains(&offset.x) {
        return baseline;
    }
    let x = point.x - bias.clamp(-0.12, 0.12) * (key.right - key.left) as f32;
    keys.iter()
        .position(|candidate| {
            candidate.top == key.top
                && candidate.bottom == key.bottom
                && candidate.left as f32 <= x
                && x < candidate.right as f32
        })
        .unwrap_or(baseline)
}

// Each pair is a capped sample weight and a mean in key widths or heights.
// The same flat representation crosses JNI and is used for local checkpoints.
pub const PROFILE_LEN: usize = 16;
const X: usize = 0;
const LEFT: usize = 2;
const RIGHT: usize = 4;
const Y: usize = 6;
const TOP: usize = 8;
const LIMIT: f32 = 0.12;
// Typical scatter of taps around their mean, in key widths and heights.
const SPREAD_X: f32 = 0.19;
const SPREAD_Y: f32 = 0.16;
const PRIOR_WEIGHT: f32 = 0.7;

#[derive(Clone, Copy, Default)]
pub struct Profile(pub [f32; PROFILE_LEN]);

fn midpoint(keys: &[KeyBounds]) -> f32 {
    let left = keys.iter().map(|k| k.left).min().unwrap_or(0);
    let right = keys.iter().map(|k| k.right).max().unwrap_or(0);
    (left as f32 + right as f32) * 0.5
}

fn row(keys: &[KeyBounds], key: &KeyBounds) -> usize {
    // JNI supplies letters in symbol-slot order. Dvorak's Q/Z sit beside
    // Space, so neither array order nor the final key identifies the third row.
    let mut above = [0; 3];
    let mut count = 0;
    for k in keys {
        if k.top < key.top && !above[..count].contains(&k.top) {
            above[count] = k.top;
            count += 1;
            if count == above.len() {
                break;
            }
        }
    }
    TOP + 2 * count
}

impl Profile {
    fn add(&mut self, i: usize, value: f32, window: f32) {
        let n = (self.0[i] + 1.).min(window);
        self.0[i] = n;
        self.0[i + 1] += (value - self.0[i + 1]) / n;
    }

    /// Only completed, unambiguous letter taps teach the profile. Exclude
    /// gaps, numbers and function keys.
    pub fn observe(&mut self, keys: &[KeyBounds], index: usize, point: Point) {
        let key = &keys[index];
        let p = relative_position(key, point);
        if !(p.x.abs() <= 0.35 && p.y.abs() <= 0.35) {
            return;
        }
        self.add(X, p.x, 10.);
        self.add(Y, p.y, 18.);
        let side = (key.left as f32 + key.right as f32) * 0.5 - midpoint(keys);
        if side.abs() > 1. {
            self.add(if side < 0. { LEFT } else { RIGHT }, p.x, 16.);
        }
        self.add(row(keys, key), p.y, 20.);
    }

    fn estimate(&self, i: usize) -> f32 {
        // Wait for five confident taps, then ramp up to full strength at ten.
        let n = self.0[i];
        if n < 5. {
            return 0.;
        }
        self.0[i + 1] * (n / 10.).min(1.)
    }

    fn horizontal(&self, edge: f32) -> f32 {
        let common = self.estimate(X);
        let a = self.estimate(LEFT);
        let b = self.estimate(RIGHT);
        // Use the same estimate on both sides of a shared edge. The thumbs
        // can have very different offsets even when both drift the same way.
        let local = if edge.abs() <= 1. {
            (a + b) * 0.5
        } else if edge < 0. {
            a
        } else {
            b
        };
        let samples = self.0[LEFT].min(self.0[RIGHT]);
        let evidence = if samples < 5. {
            0.
        } else {
            (samples / 10.).min(1.)
        };
        // A recent change of grip is visible in the short global window
        // before it reaches the slower per-thumb means.
        let lag = (common - common.clamp(a.min(b), a.max(b))).abs();
        let weight = evidence * ((a - b).abs() / 0.09).min(1.) * (1. - lag / 0.035).max(0.);
        let mean = common + (local - common) * weight;
        mean.signum() * ((mean.abs() - 0.028).max(0.) * 1.5).min(LIMIT)
    }

    fn vertical(&self, first: usize, second: usize) -> f32 {
        // Both directions must agree on the boundary. A poorly sampled row
        // contributes little, and equal opposing offsets cancel.
        let n = self.0[first] + self.0[second];
        let local = (self.estimate(first) * self.0[first] + self.estimate(second) * self.0[second])
            / n.max(1.);
        let common = self.estimate(Y);
        let weight = (n / 20.).min(1.);
        let mean = common + (local - common) * weight;
        mean.signum() * ((mean.abs() - 0.035).max(0.) * 1.25).min(LIMIT)
    }

    /// Picks the key for a tap that landed on `index`. Only taps in the outer
    /// 12% of a key can move, and only across the edge they are close to.
    /// `prior` holds a log probability per key when the current word is known.
    pub fn select(
        &self,
        keys: &[KeyBounds],
        index: usize,
        point: Point,
        prior: Option<&[f32]>,
    ) -> usize {
        let k = &keys[index];
        let p = relative_position(k, point);
        let near_x = p.x.abs() >= 0.5 - LIMIT;
        let near_y = p.y.abs() >= 0.5 - LIMIT;
        if !(-0.5..0.5).contains(&p.x) || !(-0.5..0.5).contains(&p.y) || !(near_x || near_y) {
            return index;
        }
        let beside = |other: &KeyBounds| {
            near_x
                && other.top == k.top
                && if p.x < 0. {
                    other.right == k.left
                } else {
                    other.left == k.right
                }
        };
        let across = |other: &KeyBounds| {
            near_y
                && other.left < k.right
                && other.right > k.left
                && if p.y < 0. {
                    other.bottom == k.top
                } else {
                    other.top == k.bottom
                }
        };
        // Every candidate uses the same offsets, so both sides of an edge
        // agree on where it lies.
        let edge = if p.x < 0. { k.left } else { k.right };
        let dx = self.horizontal(edge as f32 - midpoint(keys));
        let dy = keys
            .iter()
            .find(|other| across(other))
            .map_or(0., |other| self.vertical(row(keys, k), row(keys, other)));
        let score = |i: usize| {
            let q = relative_position(&keys[i], point);
            let x = (q.x - dx) / SPREAD_X;
            let y = (q.y - dy) / SPREAD_Y;
            PRIOR_WEIGHT * prior.map_or(0., |p| p[i]) - 0.5 * (x * x + y * y)
        };
        let mut best = (index, score(index));
        for (i, other) in keys.iter().enumerate() {
            if beside(other) || across(other) {
                let candidate = score(i);
                if candidate > best.1 {
                    best = (i, candidate);
                }
            }
        }
        best.0
    }
}
