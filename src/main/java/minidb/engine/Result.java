package minidb.engine;

import minidb.execution.ResultSet;
import minidb.planner.Plan;

/** The outcome of executing one statement: a message, a result set, or an EXPLAIN tree. */
public class Result {
    public enum Kind { MESSAGE, SELECT, EXPLAIN }

    public final Kind kind;
    public final String message;     // for MESSAGE / EXPLAIN text
    public final ResultSet resultSet; // for SELECT
    public final Plan plan;           // for SELECT (with runtime stats) and EXPLAIN

    private Result(Kind kind, String message, ResultSet resultSet, Plan plan) {
        this.kind = kind;
        this.message = message;
        this.resultSet = resultSet;
        this.plan = plan;
    }

    public static Result message(String msg) {
        return new Result(Kind.MESSAGE, msg, null, null);
    }

    public static Result select(ResultSet rs, Plan plan) {
        return new Result(Kind.SELECT, null, rs, plan);
    }

    public static Result explain(String text, Plan plan) {
        return new Result(Kind.EXPLAIN, text, null, plan);
    }
}
