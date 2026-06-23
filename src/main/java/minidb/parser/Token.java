package minidb.parser;

/** A lexical token produced by {@link Lexer}. */
public class Token {
    public enum Type {
        KEYWORD, IDENT, NUMBER, STRING, OPERATOR, PUNCT, STAR, EOF
    }

    public final Type type;
    public final String text;
    public final int pos;

    public Token(Type type, String text, int pos) {
        this.type = type;
        this.text = text;
        this.pos = pos;
    }

    public boolean is(Type t, String s) {
        return type == t && text.equalsIgnoreCase(s);
    }

    @Override
    public String toString() {
        return type + "(" + text + ")";
    }
}
