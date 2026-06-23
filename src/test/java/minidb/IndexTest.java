package minidb;

import minidb.index.BTreeIndex;
import minidb.index.HashIndex;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Unit tests for the B-Tree and Hash index implementations. */
class IndexTest {

    private List<Object[]> rows(long... ids) {
        List<Object[]> rows = new ArrayList<>();
        for (long id : ids) rows.add(new Object[]{ id });
        return rows;
    }

    @Test
    void btreeEqualityLookup() {
        BTreeIndex idx = BTreeIndex.build("i", "id", rows(1, 2, 2, 3), 0);
        assertEquals(List.of(1, 2), idx.lookup(2L)); // positions of the two 2s
        assertTrue(idx.lookup(99L).isEmpty());
    }

    @Test
    void btreeRangeScan() {
        BTreeIndex idx = BTreeIndex.build("i", "id", rows(1, 2, 3, 4, 5), 0);
        // 2 < id <= 4  -> ids 3 and 4 -> positions 2,3
        List<Integer> hits = idx.range(2L, false, 4L, true);
        assertEquals(2, hits.size());
        assertTrue(hits.contains(2));
        assertTrue(hits.contains(3));
    }

    @Test
    void btreeOpenEndedRange() {
        BTreeIndex idx = BTreeIndex.build("i", "id", rows(10, 20, 30), 0);
        assertEquals(2, idx.range(15L, true, null, false).size()); // >= 15 -> 20,30
        assertEquals(1, idx.range(null, false, 15L, false).size()); // < 15 -> 10
    }

    @Test
    void hashEqualityLookup() {
        HashIndex idx = HashIndex.build("h", "id", rows(5, 5, 7), 0);
        assertEquals(2, idx.lookup(5L).size());
        assertTrue(idx.lookup(8L).isEmpty());
    }

    @Test
    void hashNormalizesNumericTypes() {
        HashIndex idx = HashIndex.build("h", "id", rows(3), 0);
        assertEquals(1, idx.lookup(3.0).size()); // Double lookup matches Long key
    }

    @Test
    void hashRejectsRange() {
        HashIndex idx = HashIndex.build("h", "id", rows(1, 2), 0);
        assertThrows(UnsupportedOperationException.class,
            () -> idx.range(1L, true, 2L, true));
    }

    @Test
    void nullsAreNotIndexed() {
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{ 1L });
        rows.add(new Object[]{ null });
        rows.add(new Object[]{ 1L });
        BTreeIndex idx = BTreeIndex.build("i", "id", rows, 0);
        assertEquals(2, idx.size()); // the null row is skipped
    }
}
