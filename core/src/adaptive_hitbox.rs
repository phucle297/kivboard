use crate::layout::KeyBounds;
use crate::touch::{Point, relative_position};

/// Update a horizontal bias from confident taps near the center. Ambiguous
/// edge taps do not teach the model. Bias stays within 12% of a key width.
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
