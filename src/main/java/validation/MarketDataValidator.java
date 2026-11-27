package validation;

import fileio.MarketDataInput;
import model.DataType;

import java.math.BigDecimal;

/**
 * Contract for validating incoming market data points according to stream-specific rules.
 */
public interface MarketDataValidator {
    /**
     * @return data stream handled by this validator
     */
    DataType supportedType();

    /**
     * Validates a single input point.
     *
     * @param input raw point from input JSON
     * @param previousValidQuantity previous valid quantity for {@code GRID_LOAD} (may be null)
     * @return {@link ValidationResult} indicating acceptance or a formatted warning
     */
    ValidationResult validate(MarketDataInput input, BigDecimal previousValidQuantity);
}
