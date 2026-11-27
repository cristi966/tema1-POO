package model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/**
 * Loads daily document templates from the {@code template/} directory and instantiates fresh copies
 */
public final class TemplateLoader {
    private static final int INTERVALS_PER_DAY = 96;
    private final Map<DataType, JsonNode> templateRoots = new EnumMap<>(DataType.class);

    /**
     * Reads all six template JSON files using the provided {@link ObjectMapper}.
     *
     * @param mapper Jackson object mapper
     * @throws IOException if any template file cannot be read or parsed
     */
    public TemplateLoader(final ObjectMapper mapper) throws IOException {
        for (DataType type : DataType.values()) {
            JsonNode root = mapper.readTree(new File(type.getTemplatePath()));
            templateRoots.put(type, root);
        }
    }

    /**
     * Instantiates a fresh {@link DailyMarketDocument} for a specific date and stream type.
     *
     * @param type market data stream type
     * @param dateIso date string in {@code yyyy-MM-dd} format
     * @return initialized daily document with 96 empty slots
     */
    public DailyMarketDocument createDocumentForDate(final DataType type, final String dateIso) {
        JsonNode root = templateRoots.get(type);
        DailyMarketDocument doc = new DailyMarketDocument(type, INTERVALS_PER_DAY);
        doc.setBiddingZoneDomain(textOrDefault(root, "biddingZoneDomain", "10YRO-TEL------P"));
        doc.setResolution(textOrDefault(root, "resolution", "PT15M"));
        doc.setPeriodStart(dateIso + "T00:00");
        doc.setPeriodEnd(dateIso + "T23:59");

        if (root.hasNonNull("currencyUnit")) {
            doc.setCurrencyUnit(root.get("currencyUnit").asText());
        }
        if (root.hasNonNull("priceMeasureUnit")) {
            doc.setPriceMeasureUnit(root.get("priceMeasureUnit").asText());
        }
        if (root.hasNonNull("quantityMeasureUnit")) {
            doc.setQuantityMeasureUnit(root.get("quantityMeasureUnit").asText());
        }
        return doc;
    }

    private String textOrDefault(final JsonNode node, final String field, final String fallback) {
        if (node != null && node.hasNonNull(field)) {
            return node.get(field).asText();
        }
        return fallback;
    }
}
