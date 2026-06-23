package minidb.parser;

/** Thrown when SQL text cannot be tokenized or parsed. */
public class ParseException extends RuntimeException {
    public ParseException(String message) {
        super(message);
    }
}
