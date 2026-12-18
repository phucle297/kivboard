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

/// Shift only shared horizontal edges within the same letter row.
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
pub const PROFILE_LEN: usize = 14;
const X: usize = 0;
const LEFT: usize = 2;
const RIGHT: usize = 4;
const Y: usize = 6;
const TOP: usize = 8;
const LIMIT: f32 = 0.12;

#[derive(Clone, Copy, Default)]
pub struct Profile(pub [f32; PROFILE_LEN]);

fn midpoint(keys: &[KeyBounds]) -> f32 {
    let left = keys.iter().map(|k| k.left).min().unwrap_or(0);
    let right = keys.iter().map(|k| k.right).max().unwrap_or(0);
    (left as f32 + right as f32) * 0.5
}

fn row(keys: &[KeyBounds], key: &KeyBounds) -> usize {
    if key.top == keys[0].top {
        TOP
    } else if key.top == keys[keys.len() - 1].top {
        TOP + 4
    } else {
        TOP + 2
    }
}

impl Profile {
    fn add(&mut self, i: usize, value: f32, window: f32) {
        let n = (self.0[i] + 1.).min(window);
        self.0[i] = n;
        self.0[i + 1] += (value - self.0[i + 1]) / n;
    }

    /// Only completed, unambiguous taps teach the profile. Letter rectangles
    /// are in row-major order, excluding gaps, number and function keys.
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
        // Use the same estimate on both sides of a shared edge. Independent
        // thumb offsets matter most when they would cancel in a global mean.
        let local = if edge.abs() <= 1. {
            (a + b) * 0.5
        } else if edge < 0. {
            a
        } else {
            b
        };
        let weight = if a * b < 0. {
            (a.abs().min(b.abs()) / 0.045).min(1.)
        } else {
            0.
        };
        let mean = common + (local - common) * weight;
        mean.signum() * ((mean.abs() - 0.028).max(0.) * 1.5).min(LIMIT)
    }

    fn vertical(&self, target_row: usize) -> f32 {
        let local = self.estimate(target_row);
        let common = self.estimate(Y);
        // Favour a well-sampled row when different rows cancel each other.
        let scale = if common * local < 0. || common.abs() < 0.04 {
            1.
        } else {
            0.5
        };
        let weight = (self.0[target_row] / 16.).min(1.) * scale;
        let mean = common + (local - common) * weight;
        mean.signum() * ((mean.abs() - 0.035).max(0.) * 1.25).min(LIMIT)
    }

    pub fn select(&self, keys: &[KeyBounds], index: usize, point: Point) -> usize {
        let k = &keys[index];
        let p = relative_position(k, point);
        if !(-0.5..0.5).contains(&p.x)
            || !(-0.5..0.5).contains(&p.y)
            || p.x.abs().max(p.y.abs()) < 0.5 - LIMIT
        {
            return index;
        }
        let edge = if p.x < 0. { k.left } else { k.right };
        let dx = self.horizontal(edge as f32 - midpoint(keys));
        if p.y.abs() >= 0.5 - LIMIT {
            // A staggered row can have two neighbours along the same edge.
            // Require vertical crossing AND proximity to the other key's column.
            for (i, other) in keys.iter().enumerate() {
                let adjacent = if p.y < 0. {
                    other.bottom == k.top
                } else {
                    other.top == k.bottom
                };
                if !adjacent || other.left >= k.right || other.right <= k.left {
                    continue;
                }
                let q = relative_position(other, point);
                let dy = self.vertical(row(keys, other));
                if (p.y - dy).abs() >= 0.5 && (q.x - dx).abs() < 0.38 {
                    return i;
                }
            }
        }
        let other = adaptive_key(keys, index, point, dx);
        if keys[other].right == k.left || keys[other].left == k.right {
            other
        } else {
            index
        }
    }
}
