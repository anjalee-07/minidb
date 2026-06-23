package minidb.index;

import minidb.storage.Values;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * An ordered index backed by a {@link TreeMap}. Like a real B-Tree it keeps keys
 * sorted, so it serves both equality and range lookups in O(log n + k).
 */
public class BTreeIndex implements Index {
    private final String name;
    private final String column;
    private final TreeMap<Object, List<Integer>> tree;
    private int entryCount = 0;

    public BTreeIndex(String name, String column) {
        this.name = name;
        this.column = column;
        this.tree = new TreeMap<>(comparator());
    }

    private static Comparator<Object> comparator() {
        return Values::compare;
    }

    /** Build over a column of a table by scanning all rows once. */
    public static BTreeIndex build(String name, String column, List<Object[]> rows, int colIdx) {
        BTreeIndex idx = new BTreeIndex(name, column);
        for (int i = 0; i < rows.size(); i++) {
            Object key = rows.get(i)[colIdx];
            if (key == null) continue; // NULLs are not indexed
            idx.tree.computeIfAbsent(key, k -> new ArrayList<>()).add(i);
            idx.entryCount++;
        }
        return idx;
    }

    @Override public String name() { return name; }
    @Override public String column() { return column; }
    @Override public String kind() { return "BTree"; }
    @Override public boolean supportsRange() { return true; }
    @Override public int size() { return entryCount; }

    @Override
    public List<Integer> lookup(Object key) {
        List<Integer> hit = tree.get(key);
        return hit == null ? List.of() : hit;
    }

    @Override
    public List<Integer> range(Object low, boolean lowInc, Object high, boolean highInc) {
        Map<Object, List<Integer>> sub;
        if (low == null && high == null) {
            sub = tree;
        } else if (low == null) {
            sub = tree.headMap(high, highInc);
        } else if (high == null) {
            sub = tree.tailMap(low, lowInc);
        } else {
            sub = tree.subMap(low, lowInc, high, highInc);
        }
        List<Integer> out = new ArrayList<>();
        for (List<Integer> v : sub.values()) out.addAll(v);
        return out;
    }
}
