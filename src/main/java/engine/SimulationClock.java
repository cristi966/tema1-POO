package engine;

import lombok.Getter;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Simulates elapsed time in minutes (1 tick = 1 minute) based on command timestamps.
 */
@Getter
public final class SimulationClock {
    private LocalDateTime currentTime;
    private boolean importActive;

    /**
     * Advances the simulated clock to {@code newTimestamp} and returns elapsed minutes (ticks).
     *
     * @param newTimestamp timestamp from incoming command in ISO-8601 format
     * @return number of elapsed minutes since the previous command (0 on first command)
     */
    public long advanceTo(final String newTimestamp) {
        LocalDateTime parsed = LocalDateTime.parse(newTimestamp);
        if (currentTime == null) {
            currentTime = parsed;
            return 0L;
        }
        long elapsedMinutes = Duration.between(currentTime, parsed).toMinutes();
        if (elapsedMinutes > 0) {
            currentTime = parsed;
        }
        return Math.max(0L, elapsedMinutes);
    }

    /**
     * Activates automatic ingestion starting from {@code timestamp}.
     *
     * @param timestamp command timestamp in ISO-8601 format
     */
    public void startImport(final String timestamp) {
        advanceTo(timestamp);
        this.importActive = true;
    }

    /**
     * Deactivates automatic ingestion while allowing clock advances, {@code get}, and {@code patch}.
     *
     * @param timestamp command timestamp in ISO-8601 format
     */
    public void stopImport(final String timestamp) {
        advanceTo(timestamp);
        this.importActive = false;
    }
}