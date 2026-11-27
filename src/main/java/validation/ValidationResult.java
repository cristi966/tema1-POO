package validation;

import lombok.Getter;

/**
 * Represents the outcome of validating a single 15-minute market data point.
 */
@Getter
public final class ValidationResult {
    private final boolean valid;
    private final String warningMessage;

    private ValidationResult(final boolean valid, final String warningMessage) {
        this.valid = valid;
        this.warningMessage = warningMessage;
    }

    /**
     * @return a result indicating that the data point passed all business rules
     */
    public static ValidationResult ok() {
        return new ValidationResult(true, null);
    }

    /**
     * @param message exact warning message formatted per specification
     * @return a result indicating that the data point was rejected
     */
    public static ValidationResult warning(final String message) {
        return new ValidationResult(false, message);
    }
}
