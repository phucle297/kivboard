//! Synthetic comparison of hitboxes with and without the next-letter model.
//! Run with cargo run --release -p kivboard-core --example next_letter_bench.
//! Every fifth word is left out of the model and used only for testing.
use kivboard_core::{
    adaptive_hitbox::Profile,
    layout::Layout,
    next_letter::{NextLetter, telex_spellings},
    touch::Point,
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

const LETTERS: &str = "qwertyuiopasdfghjklzxcvbnm";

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
        .map_or(85531903, |s| s.parse::<u64>().expect("integer seed"));
    println!("text drift taps static% hitbox% letters% change% fixed broken");
    for (text, counts) in [
        ("english", include_str!("../data/en.counts")),
        ("telex", include_str!("../data/vi.counts")),
        ("plain-vi", include_str!("../data/vi.counts")),
        ("random", include_str!("../data/vi.counts")),
    ] {
        let words: Vec<_> = counts
            .lines()
            .filter_map(|line| line.split_once('\t'))
            .filter(|(word, _)| word.chars().all(char::is_alphabetic))
            .map(|(word, count)| (word, count.parse::<u32>().unwrap()))
            .collect();
        let english = text == "english";
        let train = words.iter().enumerate().filter(|(i, _)| i % 5 != 0);
        let model = NextLetter::new(train.map(|(_, &word)| word), !english);
        let mut total = 0.;
        let test: Vec<_> = words
            .iter()
            .step_by(5)
            .map(|&(word, count)| {
                total += count as f32;
                let [telex, _, plain] = telex_spellings(word);
                let typed = match text {
                    "english" => word.to_owned(),
                    "telex" => telex,
                    _ => plain,
                };
                (typed, total)
            })
            .collect();
        for drifting in [false, true] {
            let mut rng = Rng(seed);
            let (mut taps, mut fixed, mut broken) = (0, 0, 0);
            let mut wrong = [0; 3];
            for _ in 0..2000 {
                let mut profile = Profile::default();
                let spread = 0.14 + 0.1 * rng.u();
                let drift = (0.05 + 0.12 * rng.u()) * f32::from(u8::from(drifting));
                let mut typed = 0;
                while typed < 100 {
                    let pick = rng.u() * total;
                    let at = test.partition_point(|word| word.1 < pick);
                    let mut word = test[at.min(test.len() - 1)].0.clone();
                    if text == "random" {
                        word = (0..6)
                            .map(|_| LETTERS.as_bytes()[(rng.u() * 26.) as usize] as char)
                            .collect();
                    }
                    for (i, letter) in word.char_indices() {
                        typed += 1;
                        let target = LETTERS.find(letter).unwrap();
                        let key = &keys[target];
                        let centre = (key.left + key.right) as f32 / 2.;
                        let inward = if centre < 500. { drift } else { -drift };
                        let x = centre + 100. * (inward + spread * rng.normal());
                        let y = key.top as f32 + 140. * (0.5 + drift + 0.16 * rng.normal());
                        let Some(base) = keys.iter().position(|k| {
                            (k.left as f32..k.right as f32).contains(&x)
                                && (k.top as f32..k.bottom as f32).contains(&y)
                        }) else {
                            continue;
                        };
                        let point = Point { x, y };
                        let prior = model.after(&word[..i]).map(|next| {
                            LETTERS
                                .bytes()
                                .map(|key| next[usize::from(key - b'a')])
                                .collect::<Vec<_>>()
                        });
                        let hitbox = profile.select(&keys, base, point, None);
                        let letters = profile.select(&keys, base, point, prior.as_deref());
                        for (errors, pick) in wrong.iter_mut().zip([base, hitbox, letters]) {
                            *errors += usize::from(pick != target);
                        }
                        fixed += usize::from(letters == target && base != target);
                        broken += usize::from(letters != target && base == target);
                        profile.observe(&keys, base, point);
                        taps += 1;
                    }
                }
            }
            let rate = |errors: usize| 100. * errors as f64 / taps as f64;
            println!(
                "{text} {} {taps} {:.3} {:.3} {:.3} {:+.1} {fixed} {broken}",
                if drifting { "mixed" } else { "center" },
                rate(wrong[0]),
                rate(wrong[1]),
                rate(wrong[2]),
                100. * (rate(wrong[2]) / rate(wrong[1]) - 1.),
            );
        }
    }
}
