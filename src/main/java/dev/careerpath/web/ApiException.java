package dev.careerpath.web;

/** An error that maps directly to an HTTP status and a safe, user-facing message. */
public final class ApiException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() { return status; }
}
