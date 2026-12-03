package com.example.aniprince.data.error;

/**
 * Every rule violation is thrown as an AppException. Thrown inside a Firestore transaction it aborts
 * the transaction, so nothing is written.
 */
public class AppException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode code;

    public AppException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }

    public static AppException notFound(String what) {
        return new AppException(ErrorCode.NOT_FOUND, what + " not found");
    }

    public static AppException forbidden(String message) {
        return new AppException(ErrorCode.FORBIDDEN, message);
    }

    public static AppException invalid(String message) {
        return new AppException(ErrorCode.VALIDATION, message);
    }
}
