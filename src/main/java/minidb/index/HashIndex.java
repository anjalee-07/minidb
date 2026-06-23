package minidb.index;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A hash index backed by a {@link HashMap}. O(1) equality lookups, but it cannot
 * answer range queries (mirrors how real hash indexes behave).
 */
public class HashIndex implements Index {
    private final String name;
    private final String column;
    private final Map<Object, List<Integer>> map = new HashMap<>();
    private int entryCount = 0;

    public HashIndex(String name, String column) {
        this.name = name;
        this.column = column;
    }

    public static HashIndex build(String name, String column, List<Object[]> rows, int colIdx) {
        HashIndex idx = new HashIndex(name, column);
        for (int i = 0; i < rows.size(); i++) {
            Object key = rows.get(i)[colIdx];
            if (key == null) continue;
            idx.map.computeIfAbsent(normalize(key), k -> new ArrayList<>()).add(i);
            idx.entryCount++;
        }
        return idx;
    }

    /** Treat all numbers uniformly so 3 (Long) and 3.0 (Double) hash the same. */
    private static Object normalize(Object key) {
        if (key instanceof Number) return ((Number) key).doubleValue();
        return key;
    }

    @Override public String name() { return name; }
    @Override public String column() { return column; }
    @Override public String kind() { return "Hash"; }
    @Override public boolean supportsRange() { return false; }
    @Override public int size() { return entryCount; }

    @Override
    public List<Integer> lookup(Object key) {
        List<Integer> hit = map.get(normalize(key));
        return hit == null ? List.of() : hit;
    }

    @Override
    public List<Integer> range(Object low, boolean lowInc, Object high, boolean highInc) {
        throw new UnsupportedOperationException("Hash index does not support range scans");
    }
}
