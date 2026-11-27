package validation;

import fileio.MarketDataInput;
import model.DataType;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * Registry and implementations of validation rules for all six market data streams.
 */
public final class StreamValidators {
    private static final double MIN_DAM_PRICE = -500.0;
    private static final double MAX_DAM_PRICE = 4000.0;
    private static final double MIN_PROBABILITY = 0.0;
    private static final double MAX_PROBABILITY = 1.0;
    private static final double MAX_IMBALANCE_ABS = 15000.0;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal MAX_LOAD_DELTA = BigDecimal.valueOf(10000);

    private final Map<DataType, MarketDataValidator> validators = new EnumMap<>(DataType.class);

    /**
     * Initializes validators for all six supported {@link DataType} values.
     */
    public StreamValidators() {
        register(new DamPriceValidator());
        register(new DamPricePredictionValidator());
        register(new GridLoadPredictionValidator());
        register(new GridLoadValidator());
        register(new ImbalancePriceValidator());
        register(new ImbalanceVolumeValidator());
    }

    private void register(final MarketDataValidator validator) {
        validators.put(validator.supportedType(), validator);
    }

    /**
     * Validates a point for the given {@link DataType}.
     *
     * @param type market data stream type
     * @param input point payload
     * @param previousValidQuantity previous valid load quantity (used for {@code GRID_LOAD})
     * @return validation result
     */
    public ValidationResult validate(final DataType type,
                                     final MarketDataInput input,
                                     final BigDecimal previousValidQuantity) {
        MarketDataValidator validator = validators.get(type);
        if (validator == null) {
            return ValidationResult.ok();
        }
        return validator.validate(input, previousValidQuantity);
    }

    private static String formatNumber(final Number value) {
        return String.valueOf(value);
    }

    private static final class DamPriceValidator implements MarketDataValidator {
        @Override
        public DataType supportedType() {
            return DataType.DAM_PRICE;
        }

        @Override
        public ValidationResult validate(final MarketDataInput input,
                                         final BigDecimal previousValidQuantity) {
            Double price = input.priceAmount();
            if (price == null) {
                return ValidationResult.warning("PriceAmount is null; interval skipped.");
            }
            if (price < MIN_DAM_PRICE || price > MAX_DAM_PRICE) {
                return ValidationResult.warning(
                        "PriceAmount " + formatNumber(price)
                                + " is outside the market range [-500, 4000] EUR/MWh;"
                                + " interval skipped."
                );
            }
            return ValidationResult.ok();
        }
    }

    private static final class DamPricePredictionValidator implements MarketDataValidator {
        @Override
        public DataType supportedType() {
            return DataType.DAM_PRICE_PREDICTION;
        }

        @Override
        public ValidationResult validate(final MarketDataInput input,
                                         final BigDecimal previousValidQuantity) {
            Double predicted = input.predictedPriceEurMwh();
            if (predicted == null) {
                return ValidationResult.warning(
                        "PredictedPriceEurMwh is null; interval skipped."
                );
            }
            if (predicted < MIN_DAM_PRICE || predicted > MAX_DAM_PRICE) {
                return ValidationResult.warning(
                        "PredictedPriceEurMwh " + formatNumber(predicted)
                                + " is outside the market range [-500, 4000] EUR/MWh;"
                                + " interval skipped."
                );
            }

            Double spike = input.spikeProbability();
            if (spike == null) {
                return ValidationResult.warning("SpikeProbability is null; interval skipped.");
            }
            if (spike < MIN_PROBABILITY || spike > MAX_PROBABILITY) {
                return ValidationResult.warning(
                        "SpikeProbability " + formatNumber(spike)
                                + " is outside the valid range [0.0, 1.0]; interval skipped."
                );
            }
            return ValidationResult.ok();
        }
    }

    private static final class GridLoadPredictionValidator implements MarketDataValidator {
        @Override
        public DataType supportedType() {
            return DataType.GRID_LOAD_PREDICTION;
        }

        @Override
        public ValidationResult validate(final MarketDataInput input,
                                         final BigDecimal previousValidQuantity) {
            BigDecimal quantity = input.quantity();
            if (quantity == null) {
                return ValidationResult.warning("Quantity is null; interval skipped.");
            }
            if (quantity.compareTo(ZERO) < 0) {
                return ValidationResult.warning(
                        "Quantity " + formatNumber(quantity)
                                + " is below the minimum allowed value 0; interval skipped."
                );
            }

            Double reserves = input.reservesRequiredMW();
            if (reserves == null) {
                return ValidationResult.warning("ReservesRequiredMW is null; interval skipped.");
            }
            if (reserves <= 0.0) {
                return ValidationResult.warning(
                        "ReservesRequiredMW " + formatNumber(reserves)
                                + " is not positive; interval skipped."
                );
            }
            return ValidationResult.ok();
        }
    }

    private static final class GridLoadValidator implements MarketDataValidator {
        @Override
        public DataType supportedType() {
            return DataType.GRID_LOAD;
        }

        @Override
        public ValidationResult validate(final MarketDataInput input,
                                         final BigDecimal previousValidQuantity) {
            BigDecimal quantity = input.quantity();
            if (quantity == null) {
                return ValidationResult.warning("Quantity is null; interval skipped.");
            }
            if (quantity.compareTo(ZERO) < 0) {
                return ValidationResult.warning(
                        "Quantity " + formatNumber(quantity)
                                + " is below the minimum allowed value 0; interval skipped."
                );
            }
            if (previousValidQuantity != null) {
                BigDecimal delta = quantity.subtract(previousValidQuantity).abs();
                if (delta.compareTo(MAX_LOAD_DELTA) > 0) {
                    return ValidationResult.warning(
                            "Quantity change exceeds 10000 MW compared with the previous interval;"
                                    + " interval skipped."
                    );
                }
            }
            return ValidationResult.ok();
        }
    }

    private static final class ImbalancePriceValidator implements MarketDataValidator {
        @Override
        public DataType supportedType() {
            return DataType.IMBALANCE_PRICE;
        }

        @Override
        public ValidationResult validate(final MarketDataInput input,
                                         final BigDecimal previousValidQuantity) {
            Double posPrice = input.positiveImbalancePrice();
            if (posPrice == null) {
                return ValidationResult.warning(
                        "PositiveImbalancePrice is null; interval skipped."
                );
            }
            if (Math.abs(posPrice) > MAX_IMBALANCE_ABS) {
                return ValidationResult.warning(
                        "PositiveImbalancePrice " + formatNumber(posPrice)
                                + " exceeds the maximum allowed value 15000 EUR/MWh;"
                                + " interval skipped."
                );
            }

            Double negPrice = input.negativeImbalancePrice();
            if (negPrice == null) {
                return ValidationResult.warning(
                        "NegativeImbalancePrice is null; interval skipped."
                );
            }
            if (Math.abs(negPrice) > MAX_IMBALANCE_ABS) {
                return ValidationResult.warning(
                        "NegativeImbalancePrice " + formatNumber(negPrice)
                                + " exceeds the maximum allowed value 15000 EUR/MWh;"
                                + " interval skipped."
                );
            }
            return ValidationResult.ok();
        }
    }

    private static final class ImbalanceVolumeValidator implements MarketDataValidator {
        @Override
        public DataType supportedType() {
            return DataType.IMBALANCE_VOLUME;
        }

        @Override
        public ValidationResult validate(final MarketDataInput input,
                                         final BigDecimal previousValidQuantity) {
            Double posVol = input.positiveImbalanceVol();
            if (posVol == null) {
                return ValidationResult.warning(
                        "PositiveImbalanceVol is null; interval skipped."
                );
            }
            if (posVol < 0.0) {
                return ValidationResult.warning(
                        "PositiveImbalanceVol " + formatNumber(posVol)
                                + " is below the minimum allowed value 0; interval skipped."
                );
            }

            Double negVol = input.negativeImbalanceVol();
            if (negVol == null) {
                return ValidationResult.warning(
                        "NegativeImbalanceVol is null; interval skipped."
                );
            }
            if (negVol < 0.0) {
                return ValidationResult.warning(
                        "NegativeImbalanceVol " + formatNumber(negVol)
                                + " is below the minimum allowed value 0; interval skipped."
                );
            }
            return ValidationResult.ok();
        }
    }
}
