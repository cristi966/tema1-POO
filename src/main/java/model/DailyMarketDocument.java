package model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Holds metadata and all 96 fifteen-minute slots for a single day and data stream.
 */
@Data
public final class DailyMarketDocument {
    private final DataType dataType;
    private String biddingZoneDomain;
    private String periodStart;
    private String periodEnd;
    private String resolution;
    private String currencyUnit;
    private String priceMeasureUnit;
    private String quantityMeasureUnit;
    private final List<IntervalSlot> slots;

    /**
     * Creates a daily document with empty slots for all 96 intervals.
     *
     * @param dataType market data stream type
     * @param totalSlots number of intervals in a day (96)
     */
    public DailyMarketDocument(final DataType dataType, final int totalSlots) {
        this.dataType = dataType;
        this.slots = new ArrayList<>(totalSlots);
        for (int i = 1; i <= totalSlots; i++) {
            this.slots.add(new IntervalSlot(i));
        }
    }

    /**
     * Returns the slot at the given 1-based interval index.
     *
     * @param intervalIndex index in [1, 96]
     * @return corresponding {@link IntervalSlot}
     */
    public IntervalSlot getSlot(final int intervalIndex) {
        return slots.get(intervalIndex - 1);
    }
}
