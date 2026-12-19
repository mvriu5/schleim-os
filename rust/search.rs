fn near_prefix(word: &[u16], query: &[u16]) -> bool {
    // At most one substitution, extra/missing character, or adjacent swap.
    if query.len() < 4 || word.len() + 1 < query.len() {
        return false;
    }
    let first = word.iter().zip(query).take_while(|(a, b)| a == b).count();
    if first == query.len() {
        return true;
    }
    let (a, b) = (&word[first..], &query[first..]);
    if a.starts_with(&b[1..]) {
        return true;
    }
    !a.is_empty() && (a[1..].starts_with(&b[1..])
        || a[1..].starts_with(b)
        || (a.len() >= 2 && b.len() >= 2 && a[0] == b[1] && a[1] == b[0]
            && a[2..].starts_with(&b[2..])))
}

fn relevance(title: &[u16], query: &[u16]) -> u16 {
    const SPACE: u16 = 32;
    if title.starts_with(query) {
        return if title.len() == query.len() { 6 } else { 5 };
    }
    let mut matched = false;
    for (pos, window) in title.windows(query.len()).enumerate() {
        if window == query {
            if pos > 0 && title[pos-1] == SPACE {
                return 4;
            }
            matched = true;
        }
    }
    if matched {return 3;}
    let mut score = 2;
    for token in query.split(|&v| v == SPACE) {
        let mut hit = 0;
        for word in title.split(|&v| v == SPACE) {
            if word.starts_with(token) {
                hit = 2;
                break;
            }
            if near_prefix(word, token) { hit = 1; }
        }
        if hit == 0 {return 0;}
        score = score.min(hit);
    }
    score
}
