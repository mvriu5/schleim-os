//! Batch title scoring for the Android SQLite index. The WASM search uses
//! the same relevance rules. All storage belongs to a single JNI call.
include!("search.rs");

fn score(buffer: &mut [u16], count: usize, length: usize) -> bool {
    if count > 128 || length == 0 || length > 256 || count + length > buffer.len() {
        return false;
    }
    let (scores, input) = buffer.split_at_mut(count);
    let (query, mut rest) = input.split_at(length);
    for output in scores {
        let Some((&size, text)) = rest.split_first() else { return false };
        if size as usize > text.len() { return false; }
        let (title, next) = text.split_at(size as usize);
        *output = relevance(title, query);
        rest = next;
    }
    rest.is_empty()
}

/// # Safety
/// JNI owns an exclusive, aligned array of exactly `size` UTF-16 units.
#[no_mangle]
pub unsafe extern "C" fn catalog_score(p: *mut u16, size: usize, count: usize, length: usize) -> bool {
    if p.is_null() || size > 131072 { return false; }
    score(unsafe { std::slice::from_raw_parts_mut(p, size) }, count, length)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn exact_prefix_and_malformed_batches() {
        let mut data = [0,0,97,98,2,97,98,3,97,98,99];
        assert!(score(&mut data,2,2));
        assert_eq!(&data[..2], &[6,5]);
        assert!(!score(&mut data[..9],2,2));
        assert!(!score(&mut data,129,2));
        assert!(!score(&mut data,2,0));
    }
}
