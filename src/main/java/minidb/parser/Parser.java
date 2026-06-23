package minidb.parser;

import minidb.parser.ast.Expr;
import minidb.parser.ast.Statement;

import java.util.ArrayList;
import java.util.List;

/**
 * A hand-written recursive descent parser. Grammar (simplified):
 *
 * <pre>
 * statement  := load | createIndex | explain | select
 * select     := SELECT selectList FROM tableRef join* [WHERE expr]
 *               [GROUP BY exprList] [HAVING expr] [ORDER BY orderList] [LIMIT n]
 * expr       := orExpr
 * orExpr     := andExpr (OR andExpr)*
 * andExpr    := notExpr (AND notExpr)*
 * notExpr    := NOT notExpr | comparison
 * comparison := additive ((= != < > <= >=) additive | IS [NOT] NULL)?
 * additive   := multiplicative ((+ -) multiplicative)*
 * multiplicative := primary ((* /) primary)*
 * primary    := literal | aggregate | column | '(' expr ')'
 * </pre>
 */
public class Parser {
    private final List<Token> tokens;
    private int p = 0;

    public Parser(String sql) {
        this.tokens = new Lexer(sql).tokenize();
    }

    public Statement parse() {
        Statement s = parseStatement();
        if (peek().is(Token.Type.PUNCT, ";")) advance();
        if (peek().type != Token.Type.EOF) {
            throw new ParseException("Unexpected token after statement: " + peek());
        }
        return s;
    }

    private Statement parseStatement() {
        Token t = peek();
        if (t.is(Token.Type.KEYWORD, "load")) return parseLoad();
        if (t.is(Token.Type.KEYWORD, "create")) return parseCreateIndex();
        if (t.is(Token.Type.KEYWORD, "explain")) {
            advance();
            return new Statement.Explain(parseSelect());
        }
        if (t.is(Token.Type.KEYWORD, "select")) return parseSelect();
        throw new ParseException("Expected a statement (SELECT/LOAD/CREATE INDEX/EXPLAIN) but got " + t);
    }

    // ---- LOAD 'file' AS name ----
    private Statement parseLoad() {
        expectKeyword("load");
        String path = expect(Token.Type.STRING).text;
        expectKeyword("as");
        String alias = parseIdentifier();
        return new Statement.Load(path, alias);
    }

    // ---- CREATE INDEX name ON table(col) [USING HASH] ----
    private Statement parseCreateIndex() {
        expectKeyword("create");
        expectKeyword("index");
        String name = parseIdentifier();
        expectKeyword("on");
        String table = parseIdentifier();
        expectPunct("(");
        String column = parseIdentifier();
        expectPunct(")");
        boolean hash = false;
        if (peek().is(Token.Type.IDENT, "using") || peek().is(Token.Type.KEYWORD, "using")) {
            advance();
            String kind = parseIdentifier();
            hash = kind.equalsIgnoreCase("hash");
        }
        return new Statement.CreateIndex(name, table, column, hash);
    }

    // ---- SELECT ... ----
    private Statement.Select parseSelect() {
        expectKeyword("select");
        Statement.Select s = new Statement.Select();
        if (peek().is(Token.Type.KEYWORD, "distinct")) advance(); // accepted, not enforced
        s.items = parseSelectList();
        expectKeyword("from");
        s.from = parseTableRef();
        s.joins = parseJoins();
        s.where = peek().is(Token.Type.KEYWORD, "where") ? (advance() != null ? parseExpr() : null) : null;
        s.groupBy = parseGroupBy();
        s.having = peek().is(Token.Type.KEYWORD, "having") ? (advance() != null ? parseExpr() : null) : null;
        s.orderBy = parseOrderBy();
        s.limit = parseLimit();
        return s;
    }

    private List<Expr.SelectItem> parseSelectList() {
        List<Expr.SelectItem> items = new ArrayList<>();
        do {
            items.add(parseSelectItem());
        } while (matchPunct(","));
        return items;
    }

    private Expr.SelectItem parseSelectItem() {
        // bare star or qualified t.*
        if (peek().type == Token.Type.STAR) {
            advance();
            return new Expr.SelectItem(new Expr.Star(null), null);
        }
        if (peek().type == Token.Type.IDENT && peekAt(1).is(Token.Type.PUNCT, ".")
                && peekAt(2).type == Token.Type.STAR) {
            String table = advance().text; // ident
            advance(); // .
            advance(); // *
            return new Expr.SelectItem(new Expr.Star(table), null);
        }
        Expr e = parseExpr();
        String alias = null;
        if (peek().is(Token.Type.KEYWORD, "as")) {
            advance();
            alias = parseIdentifier();
        } else if (peek().type == Token.Type.IDENT) {
            alias = advance().text; // implicit alias
        }
        return new Expr.SelectItem(e, alias);
    }

    private Statement.TableRef parseTableRef() {
        String table = parseIdentifier();
        String alias = null;
        if (peek().is(Token.Type.KEYWORD, "as")) {
            advance();
            alias = parseIdentifier();
        } else if (peek().type == Token.Type.IDENT) {
            alias = advance().text;
        }
        return new Statement.TableRef(table, alias);
    }

    private List<Statement.Join> parseJoins() {
        List<Statement.Join> joins = new ArrayList<>();
        while (true) {
            Statement.Join.Kind kind;
            if (peek().is(Token.Type.KEYWORD, "inner")) { advance(); expectKeyword("join"); kind = Statement.Join.Kind.INNER; }
            else if (peek().is(Token.Type.KEYWORD, "left")) {
                advance();
                if (peek().is(Token.Type.KEYWORD, "outer")) advance();
                expectKeyword("join");
                kind = Statement.Join.Kind.LEFT;
            }
            else if (peek().is(Token.Type.KEYWORD, "join")) { advance(); kind = Statement.Join.Kind.INNER; }
            else break;
            Statement.TableRef right = parseTableRef();
            expectKeyword("on");
            Expr on = parseExpr();
            joins.add(new Statement.Join(kind, right, on));
        }
        return joins;
    }

    private List<Expr> parseGroupBy() {
        List<Expr> group = new ArrayList<>();
        if (peek().is(Token.Type.KEYWORD, "group")) {
            advance();
            expectKeyword("by");
            do {
                group.add(parseExpr());
            } while (matchPunct(","));
        }
        return group;
    }

    private List<Statement.OrderItem> parseOrderBy() {
        List<Statement.OrderItem> order = new ArrayList<>();
        if (peek().is(Token.Type.KEYWORD, "order")) {
            advance();
            expectKeyword("by");
            do {
                Expr e = parseExpr();
                boolean asc = true;
                if (peek().is(Token.Type.KEYWORD, "asc")) advance();
                else if (peek().is(Token.Type.KEYWORD, "desc")) { advance(); asc = false; }
                order.add(new Statement.OrderItem(e, asc));
            } while (matchPunct(","));
        }
        return order;
    }

    private Integer parseLimit() {
        if (peek().is(Token.Type.KEYWORD, "limit")) {
            advance();
            String n = expect(Token.Type.NUMBER).text;
            return Integer.parseInt(n);
        }
        return null;
    }

    // ---- expressions ----
    private Expr parseExpr() {
        return parseOr();
    }

    private Expr parseOr() {
        Expr left = parseAnd();
        while (peek().is(Token.Type.KEYWORD, "or")) {
            advance();
            Expr right = parseAnd();
            left = new Expr.Logical("OR", left, right);
        }
        return left;
    }

    private Expr parseAnd() {
        Expr left = parseNot();
        while (peek().is(Token.Type.KEYWORD, "and")) {
            advance();
            Expr right = parseNot();
            left = new Expr.Logical("AND", left, right);
        }
        return left;
    }

    private Expr parseNot() {
        if (peek().is(Token.Type.KEYWORD, "not")) {
            advance();
            return new Expr.Not(parseNot());
        }
        return parseComparison();
    }

    private Expr parseComparison() {
        Expr left = parseAdditive();
        if (peek().is(Token.Type.KEYWORD, "is")) {
            advance();
            boolean negated = false;
            if (peek().is(Token.Type.KEYWORD, "not")) { advance(); negated = true; }
            expectKeyword("null");
            return new Expr.IsNull(left, negated);
        }
        if (peek().type == Token.Type.OPERATOR && isComparisonOp(peek().text)) {
            String op = advance().text;
            Expr right = parseAdditive();
            return new Expr.Binary(op, left, right);
        }
        return left;
    }

    private Expr parseAdditive() {
        Expr left = parseMultiplicative();
        while (peek().type == Token.Type.OPERATOR && (peek().text.equals("+") || peek().text.equals("-"))) {
            String op = advance().text;
            Expr right = parseMultiplicative();
            left = new Expr.Binary(op, left, right);
        }
        return left;
    }

    private Expr parseMultiplicative() {
        Expr left = parsePrimary();
        while (peek().type == Token.Type.STAR
                || (peek().type == Token.Type.OPERATOR && (peek().text.equals("/") || peek().text.equals("%")))) {
            String op = peek().type == Token.Type.STAR ? "*" : peek().text;
            advance();
            Expr right = parsePrimary();
            left = new Expr.Binary(op, left, right);
        }
        return left;
    }

    private Expr parsePrimary() {
        Token t = peek();
        if (t.is(Token.Type.PUNCT, "(")) {
            advance();
            Expr e = parseExpr();
            expectPunct(")");
            return e;
        }
        if (t.type == Token.Type.NUMBER) {
            advance();
            if (t.text.contains(".")) return new Expr.Literal(Double.parseDouble(t.text));
            return new Expr.Literal(Long.parseLong(t.text));
        }
        if (t.type == Token.Type.STRING) {
            advance();
            return new Expr.Literal(t.text);
        }
        if (t.is(Token.Type.KEYWORD, "true")) { advance(); return new Expr.Literal(Boolean.TRUE); }
        if (t.is(Token.Type.KEYWORD, "false")) { advance(); return new Expr.Literal(Boolean.FALSE); }
        if (t.is(Token.Type.KEYWORD, "null")) { advance(); return new Expr.Literal(null); }
        if (isAggregate(t)) {
            return parseAggregate();
        }
        if (t.type == Token.Type.IDENT) {
            // column or qualified column
            String first = advance().text;
            if (matchPunct(".")) {
                if (peek().type == Token.Type.STAR) {
                    advance();
                    return new Expr.Star(first);
                }
                String col = parseIdentifier();
                return new Expr.Column(first, col);
            }
            return new Expr.Column(null, first);
        }
        throw new ParseException("Unexpected token in expression: " + t);
    }

    private Expr parseAggregate() {
        String func = advance().text.toUpperCase();
        expectPunct("(");
        if (peek().type == Token.Type.STAR) {
            advance();
            expectPunct(")");
            return new Expr.Aggregate(func, null, true);
        }
        if (peek().is(Token.Type.KEYWORD, "distinct")) advance();
        Expr arg = parseExpr();
        expectPunct(")");
        return new Expr.Aggregate(func, arg, false);
    }

    // ---- token helpers ----
    private boolean isAggregate(Token t) {
        if (t.type != Token.Type.KEYWORD) return false;
        switch (t.text.toLowerCase()) {
            case "count": case "sum": case "avg": case "min": case "max":
                return peekAt(1).is(Token.Type.PUNCT, "(");
            default:
                return false;
        }
    }

    private boolean isComparisonOp(String s) {
        return s.equals("=") || s.equals("!=") || s.equals("<") || s.equals(">")
                || s.equals("<=") || s.equals(">=");
    }

    private String parseIdentifier() {
        Token t = peek();
        if (t.type == Token.Type.IDENT || t.type == Token.Type.KEYWORD) {
            advance();
            return t.text;
        }
        throw new ParseException("Expected identifier but got " + t);
    }

    private Token peek() { return tokens.get(p); }
    private Token peekAt(int ahead) {
        int j = p + ahead;
        return j < tokens.size() ? tokens.get(j) : tokens.get(tokens.size() - 1);
    }
    private Token advance() { return tokens.get(p++); }

    private boolean matchPunct(String s) {
        if (peek().is(Token.Type.PUNCT, s)) { advance(); return true; }
        return false;
    }

    private Token expect(Token.Type type) {
        if (peek().type != type) throw new ParseException("Expected " + type + " but got " + peek());
        return advance();
    }

    private void expectKeyword(String kw) {
        if (!peek().is(Token.Type.KEYWORD, kw)) throw new ParseException("Expected '" + kw.toUpperCase() + "' but got " + peek());
        advance();
    }

    private void expectPunct(String s) {
        if (!peek().is(Token.Type.PUNCT, s)) throw new ParseException("Expected '" + s + "' but got " + peek());
        advance();
    }
}
