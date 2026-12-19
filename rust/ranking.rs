//! Batch scoring for the local catalogue. No imports, allocation or I/O.
//! Each slot is four u32s followed by an f64 (24 bytes, little endian).
#[repr(C)]
#[derive(Clone, Copy)]
struct Entry {
    genres: u32,
    count: u32,
    kind: u32,
    year: u32,
    value: f64,
}

const CAPACITY: usize = 8192;
const EMPTY: Entry = Entry { genres: 0, count: 0, kind: 0, year: 0, value: 0.0 };
static mut TABLE: [Entry; CAPACITY] = [EMPTY; CAPACITY];

#[no_mangle]
pub extern "C" fn table() -> *mut u8 {
    core::ptr::addr_of_mut!(TABLE).cast()
}

#[no_mangle]
pub extern "C" fn capacity() -> usize {
    CAPACITY
}

fn similarity(a: Entry, b: Entry) -> f64 {
    let common = (a.genres & b.genres).count_ones();
    let scale = (a.count as f64 * b.count as f64).max(1.0).sqrt();
    let kind = if a.kind == b.kind { 1.0 } else { 0.0 };
    let year = if a.year == 0 || b.year == 0 {
        0.0
    } else {
        (1.0 - a.year.abs_diff(b.year) as f64 / 25.0).max(0.0)
    };
    common as f64 / scale * 5.0 + kind + year
}

// Votes occupy the first slots. Replace each candidate's tie-breaker with
// the total score; keep the summation order identical to the JS implementation.
#[no_mangle]
pub extern "C" fn rank(votes: usize, candidates: usize) -> bool {
    if votes > CAPACITY || candidates > CAPACITY - votes {
        return false;
    }
    // The JS host owns the only instance and never re-enters this call.
    // Bounds above guarantee two disjoint, initialized slices.
    let entries = unsafe {
        core::slice::from_raw_parts_mut(table().cast::<Entry>(), votes + candidates)
    };
    let (history, items) = entries.split_at_mut(votes);
    for item in items {
        let mut sum = 0.0;
        for vote in history.iter() {
            sum += vote.value * similarity(*item, *vote);
        }
        item.value += sum;
    }
    true
}

// Separate scratch space keeps a title index alive across ranking calls.
// Layout in UTF-16 code units: scores, query, then length-prefixed titles.
const SLOTS: usize = 1024;
const MAX_QUERY: usize = 96;
const SEARCH_LEN: usize = 20480;
static mut SEARCH: [u16; SEARCH_LEN] = [0; SEARCH_LEN];

#[no_mangle]
pub extern "C" fn search_data() -> *mut u16 {
    core::ptr::addr_of_mut!(SEARCH).cast()
}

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

#[no_mangle]
pub extern "C" fn search(count: usize, length: usize) -> bool {
    if count > SLOTS || length == 0 || length > MAX_QUERY {
        return false;
    }
    // Same non-reentrant JS host contract as rank(). No memory allocation.
    let data = unsafe {core::slice::from_raw_parts_mut(search_data(), SEARCH_LEN)};
    let (scores, input) = data.split_at_mut(SLOTS);
    let query = &input[..length];
    let mut rest = &input[MAX_QUERY..];
    for score in &mut scores[..count] {
        let Some((&size, text)) = rest.split_first() else {return false;};
        if size as usize > text.len() {return false;}
        let (title, tail) = text.split_at(size as usize);
        *score = relevance(title, query);
        rest = tail;
    }
    true
}
