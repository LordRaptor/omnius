package lu.unreal.omnius.save;

/**
 * Thrown when a saved document can't be loaded: it is damaged, inconsistent, of another kind, or of a format version
 * that this library doesn't know. The message names the kind of document and the problem.
 */
public final class SaveFormatException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message which document has which problem
     */
    public SaveFormatException(String message) {
        super(message);
    }

    /**
     * Creates the exception.
     *
     * @param message which document has which problem
     * @param cause what was thrown because of the problem
     */
    public SaveFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
