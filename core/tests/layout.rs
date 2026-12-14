use kivboard_core::layout::Layout;

const ROWS: &[&[u32]] = &[&[1, 2, 1], &[3, 1]];

#[test]
fn fits_weighted_rows_to_odd_viewport_sizes() {
    for (width, height, expected) in [
        (
            361,
            241,
            [
                [0, 0, 90, 120],
                [90, 0, 270, 120],
                [270, 0, 361, 120],
                [0, 120, 270, 241],
                [270, 120, 361, 241],
            ],
        ),
        (
            721,
            321,
            [
                [0, 0, 180, 160],
                [180, 0, 540, 160],
                [540, 0, 721, 160],
                [0, 160, 540, 321],
                [540, 160, 721, 321],
            ],
        ),
    ] {
        let layout = Layout::fit(ROWS, width, height).unwrap();
        let bounds: Vec<_> = layout
            .keys()
            .iter()
            .map(|key| [key.left, key.top, key.right, key.bottom])
            .collect();
        assert_eq!(bounds, expected);
    }
}

#[test]
fn shared_edges_choose_the_right_or_lower_key_and_outer_edges_miss() {
    let layout = Layout::fit(ROWS, 11, 7).unwrap();
    let at = |x, y| layout.key_at(x, y).map(|key| (key.row, key.column));
    assert_eq!(at(0, 0), Some((0, 0)));
    assert_eq!(at(1, 2), Some((0, 0)));
    assert_eq!(at(2, 2), Some((0, 1)));
    assert_eq!(at(7, 2), Some((0, 1)));
    assert_eq!(at(8, 2), Some((0, 2)));
    assert_eq!(at(7, 3), Some((1, 0)));
    assert_eq!(at(8, 3), Some((1, 1)));
    assert_eq!(at(10, 6), Some((1, 1)));
    assert_eq!(at(11, 6), None);
    assert_eq!(at(10, 7), None);
}

#[test]
fn rejects_layouts_with_no_area_for_a_key() {
    assert!(Layout::fit(&[], 11, 7).is_none());
    assert!(Layout::fit(&[&[1], &[]], 11, 7).is_none());
    assert!(Layout::fit(&[&[0, 1]], 11, 7).is_none());
    assert!(Layout::fit(ROWS, 0, 7).is_none());
    assert!(Layout::fit(ROWS, 11, 1).is_none());
    assert!(Layout::fit(ROWS, 3, 7).is_none());
    assert!(Layout::fit(ROWS, 4, 2).is_some());
}

#[test]
fn large_weights_do_not_overflow_pixel_arithmetic() {
    let max = u32::MAX;
    let layout = Layout::fit(&[&[max - 1, 1]], max, max).unwrap();
    assert_eq!(layout.key_at(max - 1, max - 1).unwrap().column, 1);
    assert!(Layout::fit(&[&[max, 1]], max, max).is_none());
}
