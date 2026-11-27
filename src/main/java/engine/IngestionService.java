package engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fileio.CommandInput;
import fileio.CommandParametersInput;
import fileio.MarketDataInput;
import model.DataType;
import repository.MarketDataRepository;
import validation.StreamValidators;
import validation.ValidationResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Handles time progression and ingestion commands ({@code startImport}, {@code stopImport},
 * {@code import}, and {@code patch}).
 */
public final class IngestionService {
    private static final long TICKS_PER_INTERVAL = 15L;

    private final SimulationClock clock;
    private final MarketDataRepository repository;
    private final StreamValidators validators;
    private final ObjectMapper mapper;
    private long accumulatedTicks;

    /**
     * Creates an ingestion service coordinating clock ticks, validation, and repository updates.
     *
     * @param clock simulation clock
     * @param repository market data repository
     * @param validators stream validators registry
     * @param mapper Jackson object mapper for warning nodes
     */
    public IngestionService(final SimulationClock clock,
                           final MarketDataRepository repository,
                           final StreamValidators validators,
                           final ObjectMapper mapper) {
        this.clock = clock;
        this.repository = repository;
        this.validators = validators;
        this.mapper = mapper;
    }

    /**
     * Processes a single ingestion/control command and appends any generated {@code WARNING} nodes.
     *
     * @param command incoming command
     * @param output JSON array collecting command responses
     */
    public void handleCommand(final CommandInput command, final ArrayNode output) {
        String name = command.getCommand();
        String ts = command.getTimestamp();

        if ("startImport".equals(name)) {
            clock.startImport(ts);
            accumulatedTicks = 0L;
            return;
        }

        long elapsed = clock.advanceTo(ts);
        if (clock.isImportActive()) {
            accumulatedTicks += elapsed;
            if (accumulatedTicks >= TICKS_PER_INTERVAL) {
                accumulatedTicks %= TICKS_PER_INTERVAL;
            }
        }

        if ("stopImport".equals(name)) {
            clock.stopImport(ts);
            return;
        }

        if ("import".equals(name)) {
            if (!clock.isImportActive()) {
                return;
            }
            CommandParametersInput params = command.getParameters();
            if (params != null && params.getData() != null) {
                processPoints("import", ts, null, params.getData(), output);
            }
            return;
        }

        if ("patch".equals(name)) {
            CommandParametersInput params = command.getParameters();
            if (params != null && params.getData() != null) {
                processPoints("patch", ts, params.getDataType(), params.getData(), output);
            }
        }
    }

    private void processPoints(final String commandName,
                               final String timestamp,
                               final String explicitDataType,
                               final List<MarketDataInput> points,
                               final ArrayNode output) {
        for (MarketDataInput point : points) {
            String rawType = explicitDataType != null ? explicitDataType : point.id();
            Optional<DataType> resolved = DataType.fromId(rawType);
            if (resolved.isEmpty()) {
                continue;
            }
            DataType type = resolved.get();
            String dateIso = point.date();
            repository.ensureDocument(type, dateIso);

            int intervalIndex = repository.resolveIntervalIndex(point.interval());
            BigDecimal prevQty = type == DataType.GRID_LOAD
                    ? repository.findPreviousValidQuantity(dateIso, intervalIndex)
                    : null;

            ValidationResult result = validators.validate(type, point, prevQty);
            if (result.isValid()) {
                repository.upsertPoint(type, point);
            } else {
                ObjectNode warningNode = buildWarningNode(
                        commandName, timestamp, type, point, intervalIndex,
                        result.getWarningMessage());
                output.add(warningNode);
            }
        }
    }

    private ObjectNode buildWarningNode(final String commandName,
                                        final String timestamp,
                                        final DataType type,
                                        final MarketDataInput point,
                                        final int intervalIndex,
                                        final String message) {
        ObjectNode node = mapper.createObjectNode();
        node.put("command", commandName);
        node.put("timestamp", timestamp);
        node.put("status", "WARNING");
        node.put("id", type.getId());
        node.put("date", point.date());
        node.put("interval", point.interval());
        node.put("intervalIndex", intervalIndex);
        node.put("message", message);
        return node;
    }
}
