//! Compile against both core revisions using the instructions in docs/tiny.md.
use kivboard_core::language::LanguageModel;
use std::{env, fs, hint::black_box, path::Path, time::Instant};

fn rss() -> String {
    fs::read_to_string("/proc/self/status")
        .unwrap()
        .lines()
        .find(|s| s.starts_with("VmRSS:"))
        .unwrap()
        .to_owned()
}

fn build(lang: &str) -> LanguageModel {
    let data = |ext| fs::read_to_string(format!("core/data/{lang}.{ext}")).unwrap();
    let model = LanguageModel::with_counts(&data("txt"), &data("counts"));
    #[cfg(tiny)]
    let model = model.with_tiny(&fs::read(format!("core/data/{lang}.kvt")).unwrap());
    model
}

fn cpu_ticks() -> u64 {
    fs::read_to_string("/proc/self/stat")
        .unwrap()
        .split_whitespace()
        .skip(13)
        .take(2)
        .map(|s| s.parse::<u64>().unwrap())
        .sum()
}

fn main() {
    let args: Vec<_> = env::args().collect();
    let rounds: usize = args[2].parse().unwrap();
    let start = Instant::now();
    let models = [build("vi"), build("en")];
    println!("load {:?} {}", start.elapsed(), rss());
    for (lang, model) in ["vi", "en"].into_iter().zip(&models) {
        let prompts = fs::read_to_string(Path::new(&args[1]).join(format!("{lang}.long"))).unwrap();
        let cases: Vec<_> = prompts
            .lines()
            .map(|line| {
                let (context, target) = line.split_once('\t').unwrap();
                #[cfg(base)]
                let context = context
                    .rsplitn(3, ' ')
                    .take(2)
                    .map(str::len)
                    .sum::<usize>()
                    .checked_add(1)
                    .map(|n| &context[context.len().saturating_sub(n)..])
                    .unwrap();
                (
                    context,
                    target,
                    target
                        .char_indices()
                        .take(3)
                        .map(|(i, c)| &target[..i + c.len_utf8()])
                        .collect::<Vec<_>>(),
                )
            })
            .collect();
        let mut metrics = [0usize; 4];
        let mut next = Vec::with_capacity(cases.len() * rounds);
        let mut key = Vec::with_capacity(cases.len() * rounds * 3);
        let cpu = cpu_ticks();
        for round in 0..rounds {
            for (context, target, prefixes) in &cases {
                let t = Instant::now();
                let p = black_box(model.predict(black_box(context)));
                next.push(t.elapsed().as_nanos());
                if round == 0 {
                    metrics[0] += usize::from(p.first() == Some(target));
                    metrics[1] += usize::from(p.contains(target));
                }
                for &prefix in prefixes {
                    let t = Instant::now();
                    #[cfg(base)]
                    let c = model.complete_after(prefix, context);
                    #[cfg(tiny)]
                    let c = model.complete_using(prefix, &p);
                    key.push(t.elapsed().as_nanos());
                    if round == 0 && prefixes.len() == 3 && prefix == prefixes[0] {
                        metrics[2] += usize::from(c.iter().any(|s| s == target));
                        metrics[3] += 1;
                    }
                    black_box(c);
                }
            }
        }
        let ticks = cpu_ticks() - cpu;
        println!(
            "{lang} n={} {:?} ticks={ticks} windows={} keys={}",
            cases.len(),
            metrics,
            next.len(),
            key.len()
        );
        for times in [&mut next, &mut key] {
            times.sort_unstable();
            println!(
                "ns p50={} p95={} p99={}",
                times[times.len() / 2],
                times[times.len() * 95 / 100],
                times[times.len() * 99 / 100]
            );
        }
    }
}
