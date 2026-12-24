use kivboard_core::{
    adaptive_hitbox::{Profile, adaptive_key, learn_bias},
    layout::Layout,
    touch::Point,
};

#[test]
fn four_rows_use_distinct_vertical_offsets_even_in_symbol_order() {
    let layout = Layout::fit(&[&[1], &[1], &[1], &[1]], 100, 400).unwrap();
    let mut keys = layout.keys().to_vec();
    keys.swap(2, 3);
    let mut profile = Profile::default();
    for _ in 0..20 {
        for (i, y) in [50., 165., 335., 250.].into_iter().enumerate() {
            profile.observe(&keys, i, Point { x: 50., y });
        }
    }
    assert!(profile.0[11] > 0.14);
    assert_eq!(profile.0[13], 0.);
    assert!(profile.0[15] < -0.14);
}

#[test]
fn learning_shifts_only_the_shared_edge_and_ignores_ambiguous_taps() {
    let layout = Layout::fit(&[&[1, 1], &[1, 1]], 80, 80).unwrap();
    let bias = (0..20).fold(0.0, |bias, _| learn_bias(bias, Point { x: 0.2, y: 0.0 }));
    assert_eq!(bias, 0.12);
    assert_eq!(learn_bias(bias, Point { x: -0.49, y: 0.0 }), bias);
    assert_eq!(
        adaptive_key(layout.keys(), 1, Point { x: 42.0, y: 20.0 }, 0.0),
        1
    );
    assert_eq!(
        adaptive_key(layout.keys(), 1, Point { x: 42.0, y: 20.0 }, bias),
        0
    );
    assert_eq!(
        adaptive_key(layout.keys(), 1, Point { x: 46.0, y: 20.0 }, bias),
        1
    );
    assert_eq!(
        adaptive_key(layout.keys(), 1, Point { x: 42.0, y: 41.0 }, bias),
        1
    );
    assert_eq!(
        adaptive_key(layout.keys(), 0, Point { x: 1.0, y: 20.0 }, bias),
        0
    );
}

#[test]
fn waits_for_evidence_and_preserves_the_center_and_gaps() {
    let layout = Layout::fit(&[&[100, 100, 5, 100]], 305, 100).unwrap();
    let mut keys = layout.keys().to_vec();
    keys.remove(2);
    let mut model = Profile::default();
    let edge = Point { x: 101., y: 50. };
    for _ in 0..4 {
        model.observe(&keys, 0, Point { x: 75., y: 50. });
    }
    assert_eq!(model.select(&keys, 1, edge, None), 1);
    for _ in 0..16 {
        model.observe(&keys, 1, edge);
    }
    assert_eq!(model.select(&keys, 1, edge, None), 1);
    for _ in 0..16 {
        model.observe(&keys, 0, Point { x: 75., y: 50. });
    }
    assert_eq!(model.select(&keys, 1, edge, None), 0);
    assert_eq!(model.select(&keys, 1, Point { x: 113., y: 50. }, None), 1);
    assert_eq!(model.select(&keys, 2, Point { x: 206., y: 50. }, None), 2);
}

#[test]
fn thumbs_can_shift_opposite_edges_without_moving_the_middle() {
    let layout = Layout::fit(&[&[1; 4]], 400, 100).unwrap();
    let keys = layout.keys();
    let mut model = Profile::default();
    for _ in 0..20 {
        model.observe(keys, 0, Point { x: 70., y: 50. });
        model.observe(keys, 3, Point { x: 330., y: 50. });
    }
    assert_eq!(model.select(keys, 1, Point { x: 108., y: 50. }, None), 0);
    assert_eq!(model.select(keys, 2, Point { x: 292., y: 50. }, None), 3);
    assert_eq!(model.select(keys, 2, Point { x: 201., y: 50. }, None), 2);
}

#[test]
fn vertical_adaptation_respects_stagger_and_outer_edges() {
    let layout = Layout::fit(&[&[2, 2, 2], &[1, 2, 2, 1]], 300, 200).unwrap();
    let mut keys = layout.keys().to_vec();
    keys.remove(6);
    keys.remove(3);
    let mut model = Profile::default();
    for _ in 0..20 {
        model.observe(&keys, 1, Point { x: 150., y: 70. });
    }
    assert_eq!(model.select(&keys, 3, Point { x: 140., y: 105. }, None), 1);
    assert_eq!(model.select(&keys, 3, Point { x: 100., y: 105. }, None), 3);
    assert_eq!(model.select(&keys, 3, Point { x: 140., y: 115. }, None), 3);
    assert_eq!(model.select(&keys, 1, Point { x: 150., y: 1. }, None), 1);
}

#[test]
fn one_thumb_drifting_must_not_move_the_other_thumbs_edge() {
    let layout = Layout::fit(&[&[1; 4]], 400, 100).unwrap();
    let keys = layout.keys();
    let mut model = Profile::default();
    for _ in 0..20 {
        model.observe(keys, 0, Point { x: 70., y: 50. });
        model.observe(keys, 3, Point { x: 351., y: 50. });
    }
    assert_eq!(model.select(keys, 1, Point { x: 106., y: 50. }, None), 0);
    assert_eq!(model.select(keys, 3, Point { x: 306., y: 50. }, None), 3);
}

#[test]
fn opposing_rows_cannot_steal_each_others_taps_at_the_same_boundary() {
    let layout = Layout::fit(&[&[1], &[1]], 100, 200).unwrap();
    let keys = layout.keys();
    let mut model = Profile::default();
    for _ in 0..20 {
        model.observe(keys, 0, Point { x: 50., y: 70. });
        model.observe(keys, 1, Point { x: 50., y: 130. });
    }
    for y in 88..112 {
        let base = usize::from(y >= 100);
        assert_eq!(
            model.select(
                keys,
                base,
                Point {
                    x: 50.,
                    y: y as f32
                },
                None,
            ),
            base
        );
    }
}

#[test]
fn staggered_corner_favors_the_closer_center_only_near_the_edge() {
    let layout = Layout::fit(&[&[2, 2], &[1, 2, 1]], 200, 200).unwrap();
    let mut keys = layout.keys().to_vec();
    keys.remove(4);
    keys.remove(2);
    let model = Profile::default();
    assert_eq!(model.select(&keys, 0, Point { x: 99., y: 98. }, None), 2);
    assert_eq!(model.select(&keys, 1, Point { x: 101., y: 98. }, None), 2);
    assert_eq!(model.select(&keys, 0, Point { x: 99., y: 87. }, None), 0);
    assert_eq!(model.select(&keys, 0, Point { x: 50., y: 99. }, None), 0);
}

#[test]
fn likely_letters_only_win_across_a_close_edge() {
    let layout = Layout::fit(&[&[1; 3], &[1; 3]], 300, 200).unwrap();
    let keys = layout.keys();
    let model = Profile::default();
    let pick = |x: f32, y: f32, likely: usize| {
        let prior: Vec<f32> = (0..6)
            .map(|i| if i == likely { 0.9f32 } else { 0.002 }.ln())
            .collect();
        model.select(keys, 1, Point { x, y }, Some(&prior))
    };
    // Beside and below, but not from the middle, the far side or a diagonal.
    assert_eq!(pick(110., 50., 0), 0);
    assert_eq!(pick(150., 90., 4), 4);
    assert_eq!(pick(114., 50., 0), 1);
    assert_eq!(pick(150., 50., 0), 1);
    assert_eq!(pick(190., 50., 0), 1);
    assert_eq!(pick(110., 80., 4), 1);
    assert_eq!(pick(101., 99., 3), 1);
    assert_eq!(pick(110., 50., 1), 1);
}
