package net.i2p.router.web.helpers;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.List;
import java.util.Properties;

import net.i2p.router.RouterContext;
import org.junit.Test;

public class BanlistRendererExpiryTest {

    @Test
    public void expiredHistoricalBanIsNotActive() throws Exception {
        File routerDir = Files.createTempDirectory("ban-expiry-test").toFile();

        try {
            File logDir = new File(routerDir, "sessionbans");
            if (!logDir.mkdir()) {
                throw new IllegalStateException("Cannot create test log directory");
            }

            File logFile = new File(logDir, "sessionbans.txt");

            long banTime = System.currentTimeMillis() - 360000L;

            String timestamp = Instant.ofEpochMilli(banTime).toString();

            String record =
                timestamp + " | UNKNOWN | 192.0.2.7 | Sending bad packets | 5m\n";

            Files.write(logFile.toPath(),
                        record.getBytes(StandardCharsets.UTF_8));

            Properties env = new Properties();
            env.setProperty("i2p.dir.router", routerDir.getAbsolutePath());
            env.setProperty("i2p.dir.config", routerDir.getAbsolutePath());
            env.setProperty("i2p.dir.base", routerDir.getAbsolutePath());

            RouterContext context = new RouterContext(null, env);
            BanlistRenderer renderer = new BanlistRenderer(context);

            Method method =
                BanlistRenderer.class.getDeclaredMethod("readSessionBans");

            method.setAccessible(true);

            Object[] result = (Object[]) method.invoke(renderer);

            @SuppressWarnings("unchecked")
            List<?> ipBans = (List<?>) result[3];

            assertEquals(
                "A five-minute ban recorded six minutes ago must be expired",
                0,
                ipBans.size()
            );

        } finally {
            File logFile = new File(routerDir, "sessionbans/sessionbans.txt");
            Files.deleteIfExists(logFile.toPath());
            Files.deleteIfExists(new File(routerDir, "sessionbans").toPath());
            Files.deleteIfExists(routerDir.toPath());
        }
    };
    @Test
    public void activeHistoricalBanIsRetained() throws Exception {
        File routerDir = Files.createTempDirectory("ban-active-test").toFile();

        try {
            File logDir = new File(routerDir, "sessionbans");
            if (!logDir.mkdir()) {
                throw new IllegalStateException("Cannot create test log directory");
            }

            File logFile = new File(logDir, "sessionbans.txt");

            long banTime = System.currentTimeMillis() - 120000L;
            String timestamp = Instant.ofEpochMilli(banTime).toString();

            String record =
                timestamp + " | UNKNOWN | 192.0.2.8 | Sending bad packets | 5m\n";

            Files.write(logFile.toPath(),
                        record.getBytes(StandardCharsets.UTF_8));

            Properties env = new Properties();
            env.setProperty("i2p.dir.router", routerDir.getAbsolutePath());
            env.setProperty("i2p.dir.config", routerDir.getAbsolutePath());
            env.setProperty("i2p.dir.base", routerDir.getAbsolutePath());

            RouterContext context = new RouterContext(null, env);
            BanlistRenderer renderer = new BanlistRenderer(context);

            Method method =
                BanlistRenderer.class.getDeclaredMethod("readSessionBans");

            method.setAccessible(true);

            Object[] result = (Object[]) method.invoke(renderer);

            @SuppressWarnings("unchecked")
            List<?> ipBans = (List<?>) result[3];

            assertEquals(
                "A five-minute ban recorded two minutes ago must remain active",
                1,
                ipBans.size()
            );

            // Verify the actual expiration timestamp
            java.lang.reflect.Field expiresField =
                ipBans.get(0).getClass().getDeclaredField("expires");

            expiresField.setAccessible(true);

            long actualExpires = expiresField.getLong(ipBans.get(0));
            long expectedExpires = banTime + 300000L;

            assertEquals(
                "Expiration must be based on the original ban timestamp",
                expectedExpires,
                actualExpires
            );

        } finally {
            File logFile = new File(routerDir, "sessionbans/sessionbans.txt");
            Files.deleteIfExists(logFile.toPath());
            Files.deleteIfExists(new File(routerDir, "sessionbans").toPath());
            Files.deleteIfExists(routerDir.toPath());
        }
    }

    @Test
    public void newerBanForSameIPWins() throws Exception {
        File routerDir = Files.createTempDirectory("ban-duplicate-test").toFile();

        try {
            File logDir = new File(routerDir, "sessionbans");
            if (!logDir.mkdir()) {
                throw new IllegalStateException("Cannot create test log directory");
            }

            File logFile = new File(logDir, "sessionbans.txt");

            long now = System.currentTimeMillis();
            long firstBanTime = now - 240000L;
            long secondBanTime = now - 120000L;

            String firstRecord =
                Instant.ofEpochMilli(firstBanTime).toString() +
                " | UNKNOWN | 192.0.2.9 | Sending bad packets | 5m\n";

            String secondRecord =
                Instant.ofEpochMilli(secondBanTime).toString() +
                " | UNKNOWN | 192.0.2.9 | Sending bad packets | 5m\n";

            Files.write(
                logFile.toPath(),
                (firstRecord + secondRecord).getBytes(StandardCharsets.UTF_8)
            );

            Properties env = new Properties();
            env.setProperty("i2p.dir.router", routerDir.getAbsolutePath());
            env.setProperty("i2p.dir.config", routerDir.getAbsolutePath());
            env.setProperty("i2p.dir.base", routerDir.getAbsolutePath());

            RouterContext context = new RouterContext(null, env);
            BanlistRenderer renderer = new BanlistRenderer(context);

            Method method =
                BanlistRenderer.class.getDeclaredMethod("readSessionBans");

            method.setAccessible(true);

            Object[] result = (Object[]) method.invoke(renderer);

            @SuppressWarnings("unchecked")
            List<?> ipBans = (List<?>) result[3];

            assertEquals(
                "Duplicate IP bans must produce one active entry",
                1,
                ipBans.size()
            );

            java.lang.reflect.Field expiresField =
                ipBans.get(0).getClass().getDeclaredField("expires");

            expiresField.setAccessible(true);

            long actualExpires = expiresField.getLong(ipBans.get(0));
            long expectedExpires = secondBanTime + 300000L;

            assertEquals(
                "The newer ban must determine expiration",
                expectedExpires,
                actualExpires
            );

        } finally {
            File logFile = new File(routerDir, "sessionbans/sessionbans.txt");
            Files.deleteIfExists(logFile.toPath());
            Files.deleteIfExists(new File(routerDir, "sessionbans").toPath());
            Files.deleteIfExists(routerDir.toPath());
        }
    }
    @Test
    public void permanentHistoricalBanNeverExpires() throws Exception {
        File routerDir = Files.createTempDirectory("ban-forever-test").toFile();

        try {
            File logDir = new File(routerDir, "sessionbans");
            if (!logDir.mkdir()) {
                throw new IllegalStateException("Cannot create test log directory");
            }

            File logFile = new File(logDir, "sessionbans.txt");

            long banTime = System.currentTimeMillis() - 360000L;

            String record =
                Instant.ofEpochMilli(banTime).toString() +
                " | UNKNOWN | 192.0.2.10 | Permanent ban | FOREVER\n";

            Files.write(
                logFile.toPath(),
                record.getBytes(StandardCharsets.UTF_8)
            );

            Properties env = new Properties();
            env.setProperty("i2p.dir.router", routerDir.getAbsolutePath());
            env.setProperty("i2p.dir.config", routerDir.getAbsolutePath());
            env.setProperty("i2p.dir.base", routerDir.getAbsolutePath());

            RouterContext context = new RouterContext(null, env);
            BanlistRenderer renderer = new BanlistRenderer(context);

            Method method =
                BanlistRenderer.class.getDeclaredMethod("readSessionBans");

            method.setAccessible(true);

            Object[] result = (Object[]) method.invoke(renderer);

            @SuppressWarnings("unchecked")
            List<?> ipBans = (List<?>) result[3];

            assertEquals(
                "A permanent historical ban must remain active",
                1,
                ipBans.size()
            );

            java.lang.reflect.Field expiresField =
                ipBans.get(0).getClass().getDeclaredField("expires");

            expiresField.setAccessible(true);

            long actualExpires = expiresField.getLong(ipBans.get(0));

            assertEquals(
                "FOREVER must use the permanent expiration sentinel",
                Long.MAX_VALUE,
                actualExpires
            );

        } finally {
            File logFile = new File(routerDir, "sessionbans/sessionbans.txt");
            Files.deleteIfExists(logFile.toPath());
            Files.deleteIfExists(new File(routerDir, "sessionbans").toPath());
            Files.deleteIfExists(routerDir.toPath());
        }
    }
    @Test
    public void overflowingDurationIsRejected() throws Exception {
        RouterContext context = new RouterContext(null, new Properties());
        BanlistRenderer renderer = new BanlistRenderer(context);

        Method method = BanlistRenderer.class.getDeclaredMethod(
            "parseDuration", String.class, long.class
        );
        method.setAccessible(true);

        long banTime = System.currentTimeMillis();

        long actualExpires = (Long) method.invoke(
            renderer, "9223372036854775807d", banTime
        );

        assertEquals(
            "Overflowing duration must not create an active ban",
            banTime,
            actualExpires
        );
    }
    @Test
    public void durationParsingCompatibility() throws Exception {
        RouterContext context = new RouterContext(null, new Properties());
        BanlistRenderer renderer = new BanlistRenderer(context);

        Method method = BanlistRenderer.class.getDeclaredMethod(
            "parseDuration", String.class, long.class
        );
        method.setAccessible(true);

        long banTime = 1700000000000L;

        // Valid durations must retain their exact expiration.
        assertEquals(banTime + 500L,
            ((Long) method.invoke(renderer, "500ms", banTime)).longValue());

        assertEquals(banTime + 1800000L,
            ((Long) method.invoke(renderer, "30m", banTime)).longValue());

        assertEquals(banTime + 43200000L,
            ((Long) method.invoke(renderer, "12h", banTime)).longValue());

        assertEquals(banTime + 604800000L,
            ((Long) method.invoke(renderer, "7d", banTime)).longValue());

        // Invalid durations must not create active bans.
        for (String duration : new String[] {
                "", "invalid", "abc", "5x", "-5m", "0m"
        }) {
            assertEquals("Invalid duration: " + duration,
                banTime,
                ((Long) method.invoke(renderer, duration, banTime)).longValue());
        }

        // Addition overflow must also be rejected.
        assertEquals("Addition overflow must be rejected",
            Long.MAX_VALUE - 1000L,
            ((Long) method.invoke(
                renderer, "2000ms", Long.MAX_VALUE - 1000L)).longValue());
    }
}
