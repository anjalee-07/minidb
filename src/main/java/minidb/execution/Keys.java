package minidb.execution;

import java.util.ArrayList;
import java.util.List;

/** Builds hashable/equatable keys for joins and grouping with numeric normalization. */
final class Keys {
    private Keys() {}

    /** Normalize numbers to Double so 3 (Long) and 3.0 (Double) compare equal. */
    static Object norm(Object v) {
        if (v instanceof Number) return ((Number) v).doubleValue();
        return v;
    }

    /** A wrapper that gives value-equality and hashing over a list of cells. */
    static final class Key {
        final List<Object> parts;
        Key(List<Object> parts) { this.parts = parts; }

        @Override public boolean equals(Object o) {
            if (!(o instanceof Key)) return false;
            return parts.equals(((Key) o).parts);
        }
        @Override public int hashCode() { return parts.hashCode(); }
    }

    static Key of(Object single) {
        List<Object> p = new ArrayList<>(1);
        p.add(norm(single));
        return new Key(p);
    }

    static Key of(Object[] values) {
        List<Object> p = new ArrayList<>(values.length);
        for (Object v : values) p.add(norm(v));
        return new Key(p);
    }
}
