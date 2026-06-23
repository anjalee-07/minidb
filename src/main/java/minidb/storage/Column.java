package minidb.storage;

/** A single column definition: an optional table qualifier, a name and a type. */
public class Column {
    public final String table;   // table name or alias this column belongs to (may be null)
    public final String name;    // column name
    public DataType type;        // inferred / declared type

    public Column(String table, String name, DataType type) {
        this.table = table;
        this.name = name;
        this.type = type;
    }

    public Column(String name, DataType type) {
        this(null, name, type);
    }

    /** "table.name" when qualified, otherwise just "name". */
    public String qualifiedName() {
        return table == null ? name : table + "." + name;
    }

    /** A copy of this column re-qualified under a new table name/alias. */
    public Column withTable(String newTable) {
        return new Column(newTable, name, type);
    }

    @Override
    public String toString() {
        return qualifiedName() + ":" + type;
    }
}
