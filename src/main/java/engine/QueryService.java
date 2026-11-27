package engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fileio.CommandInput;
import fileio.CommandParametersInput;
import model.DailyMarketDocument;
import model.DataType;
import model.IntervalSlot;
import repository.MarketDataRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Handles {@code get} queries across client tiers, time ranges, and {@code LATEST} targets.
 */
public final class QueryService {
    private static final int MINUTES_PER_HOUR = 60;
    private static final int INTERVAL_MINUTES = 15;
    private static final DateTimeFormatter ISO_MINUTE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final DateTimeFormatter ISO_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final MarketDataRepository repository;
    private final ObjectMapper mapper;

    /**
     * Creates a query service backed by the in-memory market data repository.
     *
     * @param repository market data repository
     * @param mapper Jackson object mapper for output JSON nodes
     */
    public QueryService(final MarketDataRepository repository, final ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    /**
     * Executes a {@code get} command and appends its response object to {@code output}.
     *
     * @param command incoming {@code get} command
     * @param output JSON array collecting command responses
     */
    public void handleGet(final CommandInput command, final ArrayNode output) {
        String ts = command.getTimestamp();
        CommandParametersInput params = command.getParameters();
        if (params == null) {
            return;
        }

        String clientTier = params.getClientTier();
        Optional<DataType> dataTypeOpt = DataType.fromId(params.getDataType());
        if (dataTypeOpt.isEmpty()) {
            return;
        }
        DataType dataType = dataTypeOpt.get();

        if ("FREE".equals(clientTier) && dataType == DataType.DAM_PRICE_PREDICTION) {
            String fromStr = params.getStart() != null ? params.getStart() : params.getTarget();
            String toStr = params.getEnd() != null ? params.getEnd() : params.getTarget();
            output.add(buildErrorNode(
                    ts,
                    fromStr,
                    toStr,
                    "Access denied: DAM_PRICE_PREDICTION requires PREMIUM subscription."
            ));
            return;
        }

        if ("LATEST".equals(params.getTarget())) {
            handleLatestQuery(ts, dataType, output);
            return;
        }

        LocalDateTime startDt;
        LocalDateTime endDt;
        if (params.getStart() != null && params.getEnd() != null) {
            startDt = LocalDateTime.parse(params.getStart());
            endDt = LocalDateTime.parse(params.getEnd());
        } else {
            startDt = LocalDateTime.parse(params.getTarget());
            endDt = startDt.plusMinutes(INTERVAL_MINUTES);
        }

        String fromFormatted = startDt.format(ISO_MINUTE);
        String toFormatted = endDt.format(ISO_MINUTE);

        Map<String, ArrayNode> groupedByDate = new LinkedHashMap<>();
        LocalDateTime cursor = startDt;
        while (cursor.isBefore(endDt)) {
            String dateStr = cursor.toLocalDate().format(ISO_DATE);
            int idx = (cursor.getHour() * MINUTES_PER_HOUR + cursor.getMinute())
                    / INTERVAL_MINUTES + 1;
            DailyMarketDocument doc = repository.findDocument(dataType, dateStr);
            if (doc != null && idx >= 1 && idx <= doc.getSlots().size()) {
                IntervalSlot slot = doc.getSlot(idx);
                if (hasValidData(dataType, slot)) {
                    ArrayNode dayPoints = groupedByDate.computeIfAbsent(
                            dateStr, d -> mapper.createArrayNode());
                    dayPoints.add(buildPointNode(dataType, slot));
                }
            }
            cursor = cursor.plusMinutes(INTERVAL_MINUTES);
        }

        if (groupedByDate.isEmpty()) {
            output.add(buildWarningNode(
                    ts,
                    fromFormatted,
                    toFormatted,
                    "Data is not yet available. Try again later."
            ));
        } else {
            output.add(buildSuccessNode(ts, fromFormatted, toFormatted, dataType, groupedByDate));
        }
    }

    private void handleLatestQuery(final String commandTimestamp,
                                   final DataType dataType,
                                   final ArrayNode output) {
        LatestMatch latest = findLatestValidSlot(dataType);
        if (latest == null) {
            output.add(buildWarningNode(
                    commandTimestamp,
                    commandTimestamp,
                    commandTimestamp,
                    "Data is not yet available. Try again later."
            ));
            return;
        }

        int startMinutes = (latest.slot.getIntervalIndex() - 1) * INTERVAL_MINUTES;
        LocalDateTime startDt = LocalDate.parse(latest.dateIso)
                .atStartOfDay().plusMinutes(startMinutes);
        LocalDateTime endDt = startDt.plusMinutes(INTERVAL_MINUTES);

        String fromFormatted = startDt.format(ISO_MINUTE);
        String toFormatted = endDt.format(ISO_MINUTE);

        Map<String, ArrayNode> grouped = new LinkedHashMap<>();
        ArrayNode arr = mapper.createArrayNode();
        arr.add(buildPointNode(dataType, latest.slot));
        grouped.put(latest.dateIso, arr);

        var successNode = buildSuccessNode(
                commandTimestamp, fromFormatted, toFormatted, dataType, grouped);
        output.add(successNode);
    }

    private LatestMatch findLatestValidSlot(final DataType dataType) {
        MarketDataRepository.LatestSlotEntry entry = repository.findLatestValidSlot(dataType);
        if (entry == null) {
            return null;
        }
        return new LatestMatch(entry.dateIso(), entry.slot());
    }

    private boolean hasValidData(final DataType type, final IntervalSlot slot) {
        return switch (type) {
            case DAM_PRICE -> slot.getPriceAmount() != null;
            case DAM_PRICE_PREDICTION -> slot.getPredictedPriceEurMwh() != null
                    && slot.getSpikeProbability() != null;
            case GRID_LOAD_PREDICTION -> slot.getQuantity() != null
                    && slot.getReservesRequiredMW() != null;
            case GRID_LOAD -> slot.getQuantity() != null;
            case IMBALANCE_PRICE -> slot.getPositiveImbalancePrice() != null
                    && slot.getNegativeImbalancePrice() != null;
            case IMBALANCE_VOLUME -> slot.getPositiveImbalanceVol() != null
                    && slot.getNegativeImbalanceVol() != null;
        };
    }

    private ObjectNode buildPointNode(final DataType type, final IntervalSlot slot) {
        ObjectNode node = mapper.createObjectNode();
        node.put("interval", slot.formattedInterval());
        node.put("intervalIndex", slot.getIntervalIndex());

        switch (type) {
            case DAM_PRICE -> node.put("priceAmount", slot.getPriceAmount());
            case DAM_PRICE_PREDICTION -> {
                node.put("predictedPriceEurMwh", slot.getPredictedPriceEurMwh());
                node.put("spikeProbability", slot.getSpikeProbability());
            }
            case GRID_LOAD_PREDICTION, GRID_LOAD -> node.put("quantity", slot.getQuantity());
            case IMBALANCE_PRICE -> {
                node.put("positiveImbalancePrice", slot.getPositiveImbalancePrice());
                node.put("negativeImbalancePrice", slot.getNegativeImbalancePrice());
            }
            case IMBALANCE_VOLUME -> {
                node.put("positiveImbalanceVol", slot.getPositiveImbalanceVol());
                node.put("negativeImbalanceVol", slot.getNegativeImbalanceVol());
            }
            default -> {
            }
        }
        return node;
    }

    private ObjectNode buildSuccessNode(final String timestamp,
                                        final String from,
                                        final String to,
                                        final DataType dataType,
                                        final Map<String, ArrayNode> groupedByDate) {
        ObjectNode root = mapper.createObjectNode();
        root.put("command", "get");
        root.put("timestamp", timestamp);
        root.put("from", from);
        root.put("to", to);
        root.put("status", "SUCCESS");

        ArrayNode outerData = mapper.createArrayNode();
        for (Map.Entry<String, ArrayNode> entry : groupedByDate.entrySet()) {
            ObjectNode group = mapper.createObjectNode();
            group.put("id", dataType.getId());
            group.put("date", entry.getKey());
            group.set("data", entry.getValue());
            outerData.add(group);
        }
        root.set("data", outerData);
        return root;
    }

    private ObjectNode buildWarningNode(final String timestamp,
                                        final String from,
                                        final String to,
                                        final String message) {
        ObjectNode root = mapper.createObjectNode();
        root.put("command", "get");
        root.put("timestamp", timestamp);
        root.put("from", from);
        root.put("to", to);
        root.put("status", "WARNING");
        root.putNull("data");
        root.put("message", message);
        return root;
    }

    private ObjectNode buildErrorNode(final String timestamp,
                                      final String from,
                                      final String to,
                                      final String message) {
        ObjectNode root = mapper.createObjectNode();
        root.put("command", "get");
        root.put("timestamp", timestamp);
        root.put("from", from);
        root.put("to", to);
        root.put("status", "ERROR");
        root.put("message", message);
        return root;
    }

    private record LatestMatch(String dateIso, IntervalSlot slot) {
    }
}
