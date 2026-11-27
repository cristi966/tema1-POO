package model;

import java.util.Arrays;
import java.util.Optional;

/**
 * Represents the six supported energy market data streams and their template files.
 */
public enum DataType {
    DAM_PRICE("DAM_PRICE", "template/dam_prices.json"),
    DAM_PRICE_PREDICTION("DAM_PRICE_PREDICTION", "template/dam_prices_prediction.json"),
    GRID_LOAD_PREDICTION("GRID_LOAD_PREDICTION", "template/grid_load_prediction.json"),
    GRID_LOAD("GRID_LOAD", "template/grid_load.json"),
    IMBALANCE_PRICE("IMBALANCE_PRICE", "template/imbalance_prices.json"),
    IMBALANCE_VOLUME("IMBALANCE_VOLUME", "template/imbalance_volumes.json");

    private final String id;
    private final String templatePath;

    DataType(final String id, final String templatePath) {
        this.id = id;
        this.templatePath = templatePath;
    }

    /**
     * @return string identifier used in commands and output payloads
     */
    public String getId() {
        return id;
    }

    /**
     * @return relative file path to the JSON template for this data type
     */
    public String getTemplatePath() {
        return templatePath;
    }

    /**
     * Resolves a {@link DataType} from its string identifier.
     *
     * @param id raw identifier string
     * @return matching {@link DataType} if found
     */
    public static Optional<DataType> fromId(final String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(type -> type.id.equals(id))
                .findFirst();
    }
}
