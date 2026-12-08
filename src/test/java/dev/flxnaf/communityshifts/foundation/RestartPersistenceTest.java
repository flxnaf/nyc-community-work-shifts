package dev.flxnaf.communityshifts.foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import dev.flxnaf.communityshifts.CommunityShiftsApplication;

class RestartPersistenceTest {
    @TempDir
    Path tempdir;

    @Test
    void restartKeepsDataAndAddsNoDuplicateSeeds() {
        String url = "--spring.datasource.url=jdbc:h2:file:" + tempdir.resolve("restart-db").toAbsolutePath();

        long shiftid;
        long residentid;
        try (ConfigurableApplicationContext first = start(url)) {
            JdbcTemplate jdbc = first.getBean(JdbcTemplate.class);
            assertEquals(1, count(jdbc, "organizers"));
            assertEquals(3, count(jdbc, "residents"));
            assertEquals(4, count(jdbc, "shifts"));

            shiftid = jdbc.queryForObject("SELECT MIN(id) FROM shifts", Long.class);
            residentid = jdbc.queryForObject("SELECT MIN(id) FROM residents", Long.class);
            jdbc.update("INSERT INTO signups (shift_id, resident_id, status) VALUES (?, ?, 'BOOKED')",
                    shiftid, residentid);
        }

        try (ConfigurableApplicationContext second = start(url)) {
            JdbcTemplate jdbc = second.getBean(JdbcTemplate.class);
            assertEquals(1, count(jdbc, "organizers"));
            assertEquals(3, count(jdbc, "residents"));
            assertEquals(4, count(jdbc, "shifts"));
            assertEquals(1, count(jdbc, "seed_markers"));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM signups WHERE shift_id = ? AND resident_id = ?",
                    Integer.class, shiftid, residentid));
        }
    }

    private ConfigurableApplicationContext start(String url) {
        return new SpringApplicationBuilder(CommunityShiftsApplication.class)
                .web(WebApplicationType.NONE)
                .run(url);
    }

    private int count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
