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
