use kivboard_core::{
    adaptive_hitbox::{adaptive_key, learn_bias},
    layout::Layout,
    touch::Point,
};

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
