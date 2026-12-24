//! Reproducible synthetic comparison. Run with cargo run --release -p kivboard-core --example hitbox_bench.
//! Same-row scenarios reproduce the original 13200481 review seed. Extra
//! scenarios use another seed and include neighbouring rows and corrections.
use kivboard_core::{
    adaptive_hitbox::{Profile, adaptive_key, learn_bias},
    layout::Layout,
    touch::{Point, relative_position},
};

struct Rng(u64);
impl Rng {
    fn u(&mut self) -> f32 {
        self.0 = self
            .0
            .wrapping_mul(6364136223846793005)
            .wrapping_add(1442695040888963407);
        ((self.0 >> 40) as f32 + 0.5) / 16777216.0
    }
    fn normal(&mut self) -> f32 {
        (-2.0 * self.u().ln()).sqrt() * (std::f32::consts::TAU * self.u()).cos()
    }
}

#[derive(Default, Clone, Copy)]
struct Count {
    fixed: usize,
    broken: usize,
    wrong: usize,
}
fn main() {
    let layout = Layout::fit(
        &[
            &[2; 10],
            &[1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1],
            &[3, 2, 2, 2, 2, 2, 2, 2, 3],
        ],
        1000,
        420,
    )
    .unwrap();
    let keys: Vec<_> = layout
        .keys()
        .iter()
        .filter(|k| k.right - k.left == 100)
        .cloned()
        .collect();
    let seed = std::env::args()
        .nth(1)
        .map(|s| s.parse::<u64>().expect("integer seed"));
    println!("scenario taps static% old% new% change% fixed broken old_errors new_errors");
    for (label, length) in [
        ("center", 100),
        ("right", 100),
        ("inward", 100),
        ("outward", 100),
        ("switch", 100),
        ("short/right", 12),
        ("short/center", 12),
        ("long/inward", 400),
        ("2D/center", 100),
        ("2D/down", 100),
        ("2D/up", 100),
        ("2D/mixed", 100),
        ("2D/rows", 100),
        ("2D/return", 100),
        ("2D/undo", 100),
    ] {
        let same_row = !label.starts_with("2D");
        let mut rng = Rng(seed.unwrap_or(if same_row { 13200481 } else { 85531903 }));
        let mut counts = [Count::default(); 3];
        let mut n = 0;
        for _ in 0..2000 {
            let mut old = 0.0;
            let mut model = Profile::default();
            let spread = 0.14 + 0.1 * rng.u();
            let drift = 0.05 + 0.12 * rng.u();
            for t in 0..length {
                let target = ((rng.u() * 26.) as usize).min(25);
                let key = &keys[target];
                let cx = (key.left + key.right) as f32 / 2.;
                let direction = if cx < 500. {
                    1.
                } else if cx > 500. {
                    -1.
                } else {
                    0.
                };
                let bias = match label {
                    "right" | "short/right" => drift,
                    "inward" | "long/inward" | "2D/mixed" | "2D/return" | "2D/undo" => {
                        drift * direction
                    }
                    "outward" => -drift * direction,
                    "switch" => {
                        if t < length / 2 {
                            drift
                        } else {
                            -drift
                        }
                    }
                    _ => 0.0,
                };
                let vertical = match label {
                    "2D/down" | "2D/mixed" | "2D/return" | "2D/undo" => drift,
                    "2D/up" => -drift,
                    "2D/rows" => (1. - key.row as f32) * drift,
                    _ => 0.,
                };
                let point = Point {
                    x: cx + 100. * (bias + spread * rng.normal()),
                    y: key.top as f32 + 140. * (0.5 + vertical + 0.16 * rng.normal()),
                };
                if label == "2D/return" && t % 20 == 0 {
                    old = 0.;
                    for pair in model.0.chunks_exact_mut(2) {
                        if pair[0] < 6. {
                            pair.fill(0.)
                        } else {
                            pair[1] = (pair[1] * 1000.).round() / 1000.;
                        }
                    }
                }
                let Some(base) = keys.iter().position(|k| {
                    (!same_row || k.row == key.row)
                        && point.y >= k.top as f32
                        && point.y < (k.bottom as f32)
                        && point.x >= k.left as f32
                        && point.x < (k.right as f32)
                }) else {
                    continue;
                };
                let pos = relative_position(&keys[base], point);
                let got = model.select(&keys, base, point, None);
                for (c, pick) in
                    counts
                        .iter_mut()
                        .zip([base, adaptive_key(&keys, base, point, old), got])
                {
                    c.wrong += usize::from(pick != target);
                    c.fixed += usize::from(pick == target && base != target);
                    c.broken += usize::from(pick != target && base == target);
                }
                old = learn_bias(old, pos);
                // In the undo scenario assume immediate backspace for each wrong key.
                if label != "2D/undo" || got == target {
                    model.observe(&keys, base, point);
                }
                n += 1;
            }
        }
        let [base, old, new] = counts;
        let rate = |c: Count| 100. * c.wrong as f64 / n as f64;
        println!(
            "{label:14} {n:6} {:.3} {:.3} {:.3} {:+.2} {} {} {} {}",
            rate(base),
            rate(old),
            rate(new),
            100. * (rate(new) / rate(old) - 1.),
            new.fixed,
            new.broken,
            old.wrong,
            new.wrong
        );
    }
}
