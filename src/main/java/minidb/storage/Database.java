package minidb.storage;

import java.util.LinkedHashMap;
import java.util.Map;

/** A catalog of loaded tables, keyed by (case-insensitive) name. */
public class Database {
    private final Map<String, Table> tables = new LinkedHashMap<>();

    public void put(Table table) {
        tables.put(table.name.toLowerCase(), table);
    }

    public Table get(String name) {
        Table t = tables.get(name.toLowerCase());
        if (t == null) {
            throw new IllegalArgumentException("Unknown table: " + name);
        }
        return t;
    }

    public boolean contains(String name) {
        return tables.containsKey(name.toLowerCase());
    }

    public Map<String, Table> all() {
        return tables;
    }
}
