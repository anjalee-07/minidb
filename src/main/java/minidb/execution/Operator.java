package minidb.execution;

import minidb.storage.Column;

import java.util.List;

/**
 * The Volcano / iterator execution model. Every operator is opened, pulled from
 * one row at a time via {@link #next()} (which returns {@code null} at end of
 * stream), and then closed. Operators compose into a tree.
 */
public interface Operator {
    void open();

    /** The next output row, or {@code null} when the stream is exhausted. */
    Object[] next();

    void close();

    /** The schema (ordered columns) of the rows this operator produces. */
    List<Column> schema();
}
