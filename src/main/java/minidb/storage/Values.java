package minidb.storage;

/** Helpers for coercing, comparing and describing cell values. */
public final class Values {
    private Values() {}

    /** Infer the type of a single raw string cell. */
    public static DataType inferCell(String raw) {
        if (raw == null) return DataType.NULL;
        String s = raw.trim();
        if (s.isEmpty() || s.equalsIgnoreCase("null")) return DataType.NULL;
        if (s.equalsIgnoreCase("true") || s.equalsIgnoreCase("false")) return DataType.BOOLEAN;
        if (isInt(s)) return DataType.INT;
        if (isFloat(s)) return DataType.FLOAT;
        return DataType.VARCHAR;
    }

    /** Widen two candidate types into a single column type. */
    public static DataType merge(DataType a, DataType b) {
        if (a == DataType.NULL) return b;
        if (b == DataType.NULL) return a;
        if (a == b) return a;
        if (a.isNumeric() && b.isNumeric()) return DataType.FLOAT; // INT + FLOAT -> FLOAT
        return DataType.VARCHAR; // anything mixed falls back to text
    }

    /** Parse a raw string into the storage object for the given column type. */
    public static Object parse(String raw, DataType type) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty() || s.equalsIgnoreCase("null")) return null;
        switch (type) {
            case INT:
                try { return Long.parseLong(s); } catch (NumberFormatException e) { return Math.round(Double.parseDouble(s)); }
            case FLOAT:
                return Double.parseDouble(s);
            case BOOLEAN:
                return Boolean.parseBoolean(s);
            default:
                return s;
        }
    }

    private static boolean isInt(String s) {
        try { Long.parseLong(s); return true; } catch (NumberFormatException e) { return false; }
    }

    private static boolean isFloat(String s) {
        try { Double.parseDouble(s); return true; } catch (NumberFormatException e) { return false; }
    }

    /** Three-way compare with SQL-ish numeric coercion. Nulls sort first. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static int compare(Object a, Object b) {
        if (a == null && b == null) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        if (a instanceof Number && b instanceof Number) {
            return Double.compare(((Number) a).doubleValue(), ((Number) b).doubleValue());
        }
        if (a instanceof Boolean && b instanceof Boolean) {
            return Boolean.compare((Boolean) a, (Boolean) b);
        }
        if (a instanceof Comparable && a.getClass() == b.getClass()) {
            return ((Comparable) a).compareTo(b);
        }
        return a.toString().compareTo(b.toString());
    }

    public static boolean equalsValue(Object a, Object b) {
        if (a == null || b == null) return false; // NULL is never equal, even to NULL
        return compare(a, b) == 0;
    }

    public static String display(Object v) {
        if (v == null) return "NULL";
        if (v instanceof Double) {
            double d = (Double) v;
            if (d == Math.floor(d) && !Double.isInfinite(d)) {
                return String.valueOf((long) d);
            }
            return String.valueOf(d);
        }
        return v.toString();
    }
}
