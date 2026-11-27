package model;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Represents one 15-minute settlement or forecast slot (1 to 96) within a daily document.
 */
@Data
public final class IntervalSlot {
    private static final int MINUTES_PER_HOUR = 60;
    private static final int MINUTES_PER_INTERVAL = 15;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final int intervalIndex;
    private Double priceAmount;
    private Double predictedPriceEurMwh;
    private Double spikeProbability;
    private BigDecimal quantity;
    private Double reservesRequiredMW;
    private Double positiveImbalancePrice;
    private Double negativeImbalancePrice;
    private Double positiveImbalanceVol;
    private Double negativeImbalanceVol;

    /**
     * Creates an empty slot for the given 1-based interval index.
     *
     * @param intervalIndex slot index in range [1, 96]
     */
    public IntervalSlot(final int intervalIndex) {
        this.intervalIndex = intervalIndex;
    }

    /**
     * Formats the 15-minute window corresponding to {@code intervalIndex} as {@code HH:mm - HH:mm}.
     *
     * @return formatted interval string
     */
    public String formattedInterval() {
        int startMinutes = (intervalIndex - 1) * MINUTES_PER_INTERVAL;
        LocalTime startTime = LocalTime.of(
                startMinutes / MINUTES_PER_HOUR, startMinutes % MINUTES_PER_HOUR);
        LocalTime endTime = startTime.plusMinutes(MINUTES_PER_INTERVAL);
        return startTime.format(TIME_FORMATTER) + " - " + endTime.format(TIME_FORMATTER);
    }
}
