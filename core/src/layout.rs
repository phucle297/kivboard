//! Keyboard-local geometry shared by rendering and hit testing.

/// A key at a zero-based row and column, with bounds in pixels.
/// Left and top edges are inclusive; right and bottom edges are exclusive.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct KeyBounds {
    pub row: usize,
    pub column: usize,
    pub left: u32,
    pub top: u32,
    pub right: u32,
    pub bottom: u32,
}

pub struct Layout {
    keys: Vec<KeyBounds>,
}

impl Layout {
    /// Fits equal-height rows into `width` × `height` pixels. Each row fills the
    /// width using its keys' relative weights. Shared edges round down once.
    /// Returns `None` for empty rows or layouts, zero weights, row weight totals
    /// exceeding `u32::MAX`, or a viewport too small to give every key an area.
    pub fn fit(rows: &[&[u32]], width: u32, height: u32) -> Option<Self> {
        let row_count = u32::try_from(rows.len()).ok()?;
        if row_count == 0 || height < row_count || width == 0 {
            return None;
        }

        let mut keys = Vec::new();
        for (row, weights) in rows.iter().enumerate() {
            let total = weights
                .iter()
                .try_fold(0u32, |sum, &weight| sum.checked_add(weight))?;
            if total == 0 {
                return None;
            }
            let top = edge(height, row as u32, row_count);
            let bottom = edge(height, row as u32 + 1, row_count);
            let mut left = 0;
            let mut cumulative = 0;
            for (column, &weight) in weights.iter().enumerate() {
                cumulative += weight;
                let right = edge(width, cumulative, total);
                if left == right {
                    return None;
                }
                keys.push(KeyBounds {
                    row,
                    column,
                    left,
                    top,
                    right,
                    bottom,
                });
                left = right;
            }
        }
        Some(Self { keys })
    }

    /// Key bounds in row-major order, starting at the top-left of the viewport.
    pub fn keys(&self) -> &[KeyBounds] {
        &self.keys
    }

    /// Finds the key at a keyboard-local pixel, or `None` outside the layout.
    pub fn key_at(&self, x: u32, y: u32) -> Option<&KeyBounds> {
        self.keys
            .iter()
            .find(|key| key.left <= x && x < key.right && key.top <= y && y < key.bottom)
    }
}

fn edge(size: u32, part: u32, total: u32) -> u32 {
    (u64::from(size) * u64::from(part) / u64::from(total)) as u32
}
