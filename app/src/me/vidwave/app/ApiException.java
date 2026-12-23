package me.vidwave.app;

public class ApiException extends Exception {
    private static final long serialVersionUID = 1L;

    /** HTTP status code, or 0 for network errors, or -1 for bad data. */
    public final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }
}
