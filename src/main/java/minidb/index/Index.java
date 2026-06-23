package minidb.index;

import java.util.List;

/** A column index mapping key values to the row positions that contain them. */
public interface Index {
    String name();
    String column();
    String kind(); // "BTree" or "Hash"

    /** Row positions whose indexed column equals {@code key}. */
    List<Integer> lookup(Object key);

    /**
     * Row positions whose indexed column falls in the (optionally open) range.
     * B-Tree supports this; Hash indexes throw {@link UnsupportedOperationException}.
     */
    List<Integer> range(Object low, boolean lowInclusive, Object high, boolean highInclusive);

    boolean supportsRange();

    int size();
}
