package com.greendolphin.monday;

/** Failure talking to Monday. Never carries the API key, record ids or Monday's message text. */
public class MondayException extends RuntimeException {
    public enum Kind { AUTH, RATE_LIMIT, CLIENT, SERVER, IO }

    private final int status;
    private final Kind kind;
    private final String code;

    public MondayException(Kind kind, int status, String message) {
        this(kind, status, message, null);
    }

    public MondayException(Kind kind, int status, String message, String code) {
        super(message);
        this.kind = kind;
        this.status = status;
        this.code = code;
    }

    public MondayException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.status = -1;
        this.code = null;
    }

    public int status() { return status; }

    public Kind kind() { return kind; }

    /** Monday's error code (for example UNAUTHORIZED), only when it is a short upper-case code. */
    public String code() { return code; }
}
