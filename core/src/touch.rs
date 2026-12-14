//! Spatial evidence for keyboard-local taps. No editor text is involved.

use crate::layout::KeyBounds;

#[derive(Clone, Copy, Debug)]
pub struct Point {
    pub x: f32,
    pub y: f32,
}

/// Signed displacement from the key center, measured in key widths/heights.
pub fn relative_position(key: &KeyBounds, point: Point) -> Point {
    Point {
        x: (point.x - key.left as f32) / (key.right - key.left) as f32 - 0.5,
        y: (point.y - key.top as f32) / (key.bottom - key.top) as f32 - 0.5,
    }
}

/// Nearby keys ranked by squared normalized distance, closest first.
pub fn tap_candidates(keys: &[KeyBounds], point: Point) -> Vec<(usize, f32)> {
    let mut candidates: Vec<_> = keys
        .iter()
        .enumerate()
        .filter_map(|(index, key)| {
            let offset = relative_position(key, point);
            let score = offset.x * offset.x + offset.y * offset.y;
            (score <= 1.0).then_some((index, score))
        })
        .collect();
    candidates.sort_by(|a, b| a.1.total_cmp(&b.1).then(a.0.cmp(&b.0)));
    candidates
}
