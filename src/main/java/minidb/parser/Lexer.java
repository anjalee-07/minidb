package minidb.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Converts a raw SQL string into a list of {@link Token}s. */
public class Lexer {
    private static final Set<String> KEYWORDS = Set.of(
        "select", "from", "where", "and", "or", "not", "join", "inner", "left",
        "outer", "on", "group", "by", "having", "order", "asc", "desc", "limit",
        "as", "count", "sum", "avg", "min", "max", "load", "create", "index",
        "explain", "true", "false", "null", "distinct", "is"
    );

    private final String src;
    private int i = 0;

    public Lexer(String src) {
        this.src = src;
    }

    public List<Token> tokenize() {
        List<Token> tokens = new ArrayList<>();
        while (i < src.length()) {
            char c = src.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            // line comments: -- ... and # ...
            if (c == '-' && peek(1) == '-') { skipLine(); continue; }
            if (c == '#') { skipLine(); continue; }
            int start = i;
            if (c == '\'' || c == '"') {
                tokens.add(readString(c, start));
            } else if (Character.isDigit(c) || (c == '.' && Character.isDigit(peek(1)))) {
                tokens.add(readNumber(start));
            } else if (Character.isLetter(c) || c == '_') {
                tokens.add(readIdent(start));
            } else if (c == '*') {
                i++;
                tokens.add(new Token(Token.Type.STAR, "*", start));
            } else if ("+-/%".indexOf(c) >= 0) {
                i++;
                tokens.add(new Token(Token.Type.OPERATOR, String.valueOf(c), start));
            } else if (c == '<' || c == '>' || c == '=' || c == '!') {
                tokens.add(readComparison(start));
            } else if (c == ',' || c == '(' || c == ')' || c == ';' || c == '.') {
                i++;
                tokens.add(new Token(Token.Type.PUNCT, String.valueOf(c), start));
            } else {
                throw new ParseException("Unexpected character '" + c + "' at position " + i);
            }
        }
        tokens.add(new Token(Token.Type.EOF, "", src.length()));
        return tokens;
    }

    private Token readString(char quote, int start) {
        i++; // opening quote
        StringBuilder sb = new StringBuilder();
        while (i < src.length()) {
            char c = src.charAt(i);
            if (c == quote) {
                if (peek(1) == quote) { sb.append(quote); i += 2; continue; }
                i++;
                return new Token(Token.Type.STRING, sb.toString(), start);
            }
            sb.append(c);
            i++;
        }
        throw new ParseException("Unterminated string literal at position " + start);
    }

    private Token readNumber(int start) {
        while (i < src.length() && (Character.isDigit(src.charAt(i)) || src.charAt(i) == '.')) {
            i++;
        }
        return new Token(Token.Type.NUMBER, src.substring(start, i), start);
    }

    private Token readIdent(int start) {
        while (i < src.length() && (Character.isLetterOrDigit(src.charAt(i)) || src.charAt(i) == '_')) {
            i++;
        }
        String text = src.substring(start, i);
        Token.Type type = KEYWORDS.contains(text.toLowerCase()) ? Token.Type.KEYWORD : Token.Type.IDENT;
        return new Token(type, text, start);
    }

    private Token readComparison(int start) {
        char c = src.charAt(i);
        char n = peek(1);
        String op;
        if (c == '<' && n == '=') { op = "<="; i += 2; }
        else if (c == '>' && n == '=') { op = ">="; i += 2; }
        else if (c == '<' && n == '>') { op = "!="; i += 2; }
        else if (c == '!' && n == '=') { op = "!="; i += 2; }
        else if (c == '=') { op = "="; i += 1; }
        else if (c == '<') { op = "<"; i += 1; }
        else if (c == '>') { op = ">"; i += 1; }
        else throw new ParseException("Bad operator at position " + start);
        return new Token(Token.Type.OPERATOR, op, start);
    }

    private void skipLine() {
        while (i < src.length() && src.charAt(i) != '\n') i++;
    }

    private char peek(int ahead) {
        int j = i + ahead;
        return j < src.length() ? src.charAt(j) : '\0';
    }
}
