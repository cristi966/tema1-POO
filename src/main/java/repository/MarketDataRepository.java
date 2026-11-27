package repository;

import fileio.MarketDataInput;
import model.DailyMarketDocument;
import model.DataType;
import model.IntervalSlot;
import model.TemplateLoader;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory repository storing daily documents (96 slots each) per {@link DataType} and date.
 */
public final class MarketDataRepository {
    private static final int MINUTES_PER_HOUR = 60;
    private static final int MINUTES_PER_INTERVAL = 15;
    private static final int MAX_INTERVAL_INDEX = 96;

    private final TemplateLoader templateLoader;
    private final Map<DataType, Map<String, DailyMarketDocument>> store =
            new EnumMap<>(DataType.class);

    /**
     * Creates a repository backed by the given {@link TemplateLoader}.
     *
     * @param templateLoader loader providing daily document templates
     */
    public MarketDataRepository(final TemplateLoader templateLoader) {
        this.templateLoader = templateLoader;
        for (DataType type : DataType.values()) {
            store.put(type, new HashMap<>());
        }
    }

    /**
     * Ensures a daily document exists for {@code type} and {@code dateIso}
     * (initialized once per day).
     *
     * @param type market data stream type
     * @param dateIso date string in {@code yyyy-MM-dd} format
     * @return existing or newly created {@link DailyMarketDocument}
     */
    public DailyMarketDocument ensureDocument(final DataType type, final String dateIso) {
        Map<String, DailyMarketDocument> byDate = store.get(type);
        return byDate.computeIfAbsent(
                dateIso, d -> templateLoader.createDocumentForDate(type, d));
    }

    /**
     * Finds an existing daily document without creating a new template.
     *
     * @param type market data stream type
     * @param dateIso date string in {@code yyyy-MM-dd} format
     * @return document if present, or {@code null}
     */
    public DailyMarketDocument findDocument(final DataType type, final String dateIso) {
        return store.get(type).get(dateIso);
    }

    /**
     * Inserts or retroactively updates a validated point in the repository.
     *
     * @param type market data stream type
     * @param input validated input point
     * @return 1-based {@code intervalIndex} in range [1, 96]
     */
    public int upsertPoint(final DataType type, final MarketDataInput input) {
        DailyMarketDocument doc = ensureDocument(type, input.date());
        int index = resolveIntervalIndex(input.interval());
        IntervalSlot slot = doc.getSlot(index);

        slot.setPriceAmount(input.priceAmount());
        slot.setPredictedPriceEurMwh(input.predictedPriceEurMwh());
        slot.setSpikeProbability(input.spikeProbability());
        slot.setQuantity(input.quantity());
        slot.setReservesRequiredMW(input.reservesRequiredMW());
        slot.setPositiveImbalancePrice(input.positiveImbalancePrice());
        slot.setNegativeImbalancePrice(input.negativeImbalancePrice());
        slot.setPositiveImbalanceVol(input.positiveImbalanceVol());
        slot.setNegativeImbalanceVol(input.negativeImbalanceVol());
        return index;
    }

    /**
     * Finds the most recent valid quantity before {@code targetIndex} on {@code dateIso}
     * for {@code GRID_LOAD}.
     *
     * @param dateIso date string in {@code yyyy-MM-dd} format
     * @param targetIndex current slot index in [1, 96]
     * @return previous valid quantity if available, or {@code null}
     */
    public BigDecimal findPreviousValidQuantity(final String dateIso, final int targetIndex) {
        DailyMarketDocument doc = findDocument(DataType.GRID_LOAD, dateIso);
        if (doc == null) {
            return null;
        }
        for (int i = targetIndex - 1; i >= 1; i--) {
            BigDecimal q = doc.getSlot(i).getQuantity();
            if (q != null) {
                return q;
            }
        }
        return null;
    }

    /**
     * Finds the latest non-null slot across all stored dates for a given {@link DataType}.
     *
     * @param type market data stream type
     * @return pair of date string and {@link IntervalSlot}, or {@code null} if none exists
     */
    public LatestSlotEntry findLatestValidSlot(final DataType type) {
        Map<String, DailyMarketDocument> byDate = store.get(type);
        List<String> datesDesc = new ArrayList<>(byDate.keySet());
        datesDesc.sort(Comparator.reverseOrder());

        for (String dateIso : datesDesc) {
            DailyMarketDocument doc = byDate.get(dateIso);
            List<IntervalSlot> slots = doc.getSlots();
            for (int i = slots.size() - 1; i >= 0; i--) {
                IntervalSlot slot = slots.get(i);
                if (hasAnyValue(type, slot)) {
                    return new LatestSlotEntry(dateIso, slot);
                }
            }
        }
        return null;
    }

    private boolean hasAnyValue(final DataType type, final IntervalSlot slot) {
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

    /**
     * Holds a matching date and slot returned from latest-slot lookup.
     *
     * @param dateIso date string in {@code yyyy-MM-dd} format
     * @param slot matching 15-minute slot
     */
    public record LatestSlotEntry(String dateIso, IntervalSlot slot) {
    }

    /**
     * Resolves 1-based {@code intervalIndex} (1..96) from an interval string like
     * {@code "00:00-00:15"} or {@code "00:00 - 00:15"}.
     *
     * @param interval interval string
     * @return interval index in [1, 96]
     */
    public int resolveIntervalIndex(final String interval) {
        if (interval == null || interval.isBlank()) {
            return 1;
        }
        String startPart = interval.split("-")[0].trim();
        String[] parts = startPart.split(":");
        int hours = Integer.parseInt(parts[0].trim());
        int minutes = Integer.parseInt(parts[1].trim());
        int totalMinutes = hours * MINUTES_PER_HOUR + minutes;
        int index = (totalMinutes / MINUTES_PER_INTERVAL) + 1;
        if (index < 1) {
            return 1;
        }
        return Math.min(index, MAX_INTERVAL_INDEX);
    }
}
