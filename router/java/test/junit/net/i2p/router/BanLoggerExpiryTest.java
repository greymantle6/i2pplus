package net.i2p.router;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import org.junit.Test;

public class BanLoggerExpiryTest {

    private static boolean hasActiveBan(String timestamp,
                                        String duration,
                                        String ip) throws Exception {
        File logFile = File.createTempFile("banlogger-expiry-", ".txt");

        try {
            String record = timestamp +
                " | UNKNOWN | 192.0.2.10 | Test ban | " +
                duration + " | | | | \n";

            Files.write(logFile.toPath(),
                        record.getBytes(StandardCharsets.UTF_8));

            BanLogger logger = new BanLogger();

            Field logFileField =
                BanLogger.class.getDeclaredField("_logFile");
            logFileField.setAccessible(true);
            logFileField.set(logger, logFile);

            Method method =
                BanLogger.class.getDeclaredMethod(
                    "hasActiveBan", String.class);
            method.setAccessible(true);

            return (Boolean) method.invoke(logger, ip);
        } finally {
            Files.deleteIfExists(logFile.toPath());
        }
    }

    private static String timestamp(long time) {
        SimpleDateFormat fmt = new SimpleDateFormat(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        return fmt.format(new Date(time));
    }

    @Test
    public void expiredHistoricalBanDoesNotSuppressLogging()
            throws Exception {
        long banTime = System.currentTimeMillis() - 3600000L;

        assertFalse(
            "An expired historical ban must not suppress new logging",
            hasActiveBan(timestamp(banTime), "5m", "192.0.2.10")
        );
    }

    @Test
    public void activeHistoricalBanSuppressesLogging()
            throws Exception {
        long banTime = System.currentTimeMillis() - 60000L;

        assertTrue(
            "An active historical ban must suppress duplicate logging",
            hasActiveBan(timestamp(banTime), "5m", "192.0.2.10")
        );
    }

    @Test
    public void permanentHistoricalBanSuppressesLogging()
            throws Exception {
        long banTime = System.currentTimeMillis() - 86400000L;

        assertTrue(
            "A permanent ban must suppress duplicate logging",
            hasActiveBan(timestamp(banTime), "FOREVER", "192.0.2.10")
        );
    }

    @Test
    public void unrelatedIPDoesNotSuppressLogging()
            throws Exception {
        long banTime = System.currentTimeMillis() - 60000L;

        assertFalse(
            "An unrelated IP must not be suppressed",
            hasActiveBan(timestamp(banTime), "5m", "192.0.2.11")
        );
    }
    @Test
    public void malformedTimestampDoesNotSuppressLogging()
            throws Exception {
        assertFalse(
            "A malformed historical timestamp must not suppress new logging",
            hasActiveBan(
                "not-a-valid-timestamp",
                "FOREVER",
                "192.0.2.10"
            )
        );
    }
    @Test
    public void invalidCalendarDateDoesNotSuppressLogging()
            throws Exception {
        assertFalse(
            "An invalid calendar date must not suppress new logging",
            hasActiveBan(
                "2099-02-30T12:00:00.000Z",
                "FOREVER",
                "192.0.2.10"
            )
        );
    }
    @Test
    public void overflowingDurationIsRejected()
            throws Exception {
        Method method = BanLogger.class.getDeclaredMethod(
            "parseDuration", String.class, long.class
        );
        method.setAccessible(true);

        long banTime = 1700000000000L;

        long multiplicationResult = (Long) method.invoke(
            null, "9223372036854775807d", banTime
        );

        org.junit.Assert.assertEquals(
            "Multiplication overflow must not create an active ban",
            banTime,
            multiplicationResult
        );

        long nearMaximum = Long.MAX_VALUE - 1000L;

        long additionResult = (Long) method.invoke(
            null, "2000ms", nearMaximum
        );

        org.junit.Assert.assertEquals(
            "Addition overflow must not create an active ban",
            nearMaximum,
            additionResult
        );
    }
    @Test
    public void durationParsingCompatibility() throws Exception {
        Method method = BanLogger.class.getDeclaredMethod(
            "parseDuration", String.class, long.class
        );
        method.setAccessible(true);

        long banTime = 1700000000000L;

        String[] durations = {
            "500ms", "30m", "12h", "7d", "500"
        };

        long[] expectedOffsets = {
            500L, 1800000L, 43200000L, 604800000L, 500L
        };

        for (int i = 0; i < durations.length; i++) {
            long actual = (Long) method.invoke(
                null, durations[i], banTime
            );

            org.junit.Assert.assertEquals(
                "Incorrect expiration for " + durations[i],
                banTime + expectedOffsets[i],
                actual
            );
        }

        for (String duration : new String[] {
                "", "invalid", "5x", "-5m", "0m"
        }) {
            long actual = (Long) method.invoke(
                null, duration, banTime
            );

            org.junit.Assert.assertEquals(
                "Invalid duration must be rejected: " + duration,
                banTime,
                actual
            );
        }
    }
}
