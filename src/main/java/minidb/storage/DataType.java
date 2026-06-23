package minidb.storage;

/** The column data types MiniDB understands. */
public enum DataType {
    INT,
    FLOAT,
    BOOLEAN,
    VARCHAR,
    NULL;

    /** True when this type holds a number (INT or FLOAT). */
    public boolean isNumeric() {
        return this == INT || this == FLOAT;
    }
}
