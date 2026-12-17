//! Compare the seed and expanded models on held-out prompts from import_tatoeba.py.
use kivboard_core::language::LanguageModel;
use std::{env, fs, path::Path};

fn main() {
    let dir = env::args()
        .nth(1)
        .expect("directory containing vi.eval and en.eval");
    for lang in ["vi", "en"] {
        let read = |ext| {
            fs::read_to_string(
                Path::new(env!("CARGO_MANIFEST_DIR")).join(format!("data/{lang}.{ext}")),
            )
            .unwrap()
        };
        let corpus = read("txt");
        let prompts = fs::read_to_string(Path::new(&dir).join(format!("{lang}.eval"))).unwrap();
        for counts in [String::new(), read("counts")] {
            let model = LanguageModel::with_counts(&corpus, &counts);
            let (mut first, mut three, mut completions, mut total, mut prefixes) = (0, 0, 0, 0, 0);
            for line in prompts.lines() {
                let (context, target) = line.split_once('\t').unwrap();
                let context = context.trim();
                let predictions = model.predict(context);
                total += 1;
                first += usize::from(predictions.first() == Some(&target));
                three += usize::from(predictions.contains(&target));
                if target.chars().count() >= 3 {
                    let prefix = target.chars().next().unwrap().to_string();
                    let candidates = if counts.is_empty() {
                        model.completions(&prefix)
                    } else {
                        model.complete_after(&prefix, context)
                    };
                    completions += usize::from(candidates.iter().any(|w| w == target));
                    prefixes += 1;
                }
            }
            println!(
                "{lang} {} words, top1 {first}/{total}, top3 {three}/{total}, completion {completions}/{prefixes}",
                model.words().count()
            );
            for phrase in if lang == "vi" {
                ["xin", "xin chào", "tiếng", "cảm", "điện"]
            } else {
                ["thank", "how are", "good", "see you", "would like"]
            } {
                println!("{phrase}: {:?}", model.predict(phrase));
            }
        }
    }
}
