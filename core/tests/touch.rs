use kivboard_core::{
    layout::Layout,
    touch::{Point, relative_position, tap_candidates},
};

#[test]
fn ranks_the_center_then_neighbors_and_scales_with_geometry() {
    for scale in [1, 3] {
        let layout = Layout::fit(&[&[1, 1, 1]], 120 * scale, 40 * scale).unwrap();
        let point = Point {
            x: (42 * scale) as f32,
            y: (30 * scale) as f32,
        };
        let candidates = tap_candidates(layout.keys(), point);
        assert_eq!(candidates.iter().map(|c| c.0).collect::<Vec<_>>(), [1, 0]);
        let offset = relative_position(&layout.keys()[1], point);
        assert!((offset.x + 0.45).abs() < 0.00001);
        assert_eq!(offset.y, 0.25);
        assert!(tap_candidates(layout.keys(), Point { x: -1000.0, y: 0.0 }).is_empty());
    }
}
