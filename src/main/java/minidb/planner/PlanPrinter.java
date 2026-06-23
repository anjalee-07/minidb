package minidb.planner;

import java.util.Map;

/** Renders a {@link Plan} tree as an indented ASCII tree for the EXPLAIN command. */
public final class PlanPrinter {
    private PlanPrinter() {}

    public static String toText(Plan root) {
        StringBuilder sb = new StringBuilder();
        sb.append(line(root)).append('\n');
        renderChildren(root, "", sb);
        return sb.toString();
    }

    private static void renderChildren(Plan node, String prefix, StringBuilder sb) {
        for (int i = 0; i < node.children.size(); i++) {
            Plan c = node.children.get(i);
            boolean last = i == node.children.size() - 1;
            sb.append(prefix).append(last ? "└─ " : "├─ ").append(line(c)).append('\n');
            renderChildren(c, prefix + (last ? "   " : "│  "), sb);
        }
    }

    private static String line(Plan node) {
        StringBuilder sb = new StringBuilder();
        sb.append(node.label());
        Map<String, String> details = node.details();
        if (!details.isEmpty()) {
            sb.append("  [");
            boolean first = true;
            for (Map.Entry<String, String> e : details.entrySet()) {
                if (!first) sb.append(", ");
                sb.append(e.getKey()).append('=').append(e.getValue());
                first = false;
            }
            sb.append(']');
        }
        if (node.actualRows >= 0) {
            sb.append("  (rows=").append(node.actualRows);
            if (node.actualMs >= 0) sb.append(String.format(", %.2fms", node.actualMs));
            sb.append(')');
        } else if (node.estRows >= 0) {
            sb.append("  (est. rows=").append(node.estRows).append(')');
        }
        return sb.toString();
    }
}
