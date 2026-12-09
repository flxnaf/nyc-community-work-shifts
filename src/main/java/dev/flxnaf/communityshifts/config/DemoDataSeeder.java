package dev.flxnaf.communityshifts.config;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import dev.flxnaf.communityshifts.domain.Borough;

@Component
public class DemoDataSeeder implements ApplicationRunner {
    public static final String DEMO_MARKER = "demo-profiles-and-shifts-v1";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;

    private final boolean hosted;

    public DemoDataSeeder(JdbcTemplate jdbc, TransactionTemplate tx, Clock clock,
                          @Value("${community.hosted-demo:false}") boolean hosted) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.clock = clock;
        this.hosted = hosted;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedIfNeeded();
    }

    public boolean seedIfNeeded() {
        Boolean added = tx.execute(status -> {
            // A Vercel deployment can cold-start multiple copies of the app at once.
            if (hosted) {
                jdbc.queryForList("SELECT pg_advisory_xact_lock(4172602)");
            }
            Integer existing = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM seed_markers WHERE marker = ?", Integer.class, DEMO_MARKER);
            if (existing != null && existing > 0) {
                return false;
            }
            jdbc.update("INSERT INTO seed_markers (marker, applied_at) VALUES (?, ?)",
                    DEMO_MARKER, Timestamp.valueOf(LocalDateTime.now(clock)));
            insertDemoData();
            return true;
        });
        return Boolean.TRUE.equals(added);
    }

    private void insertDemoData() {
        long organizerid = insertProfile("organizers", "Harbor District Volunteer Desk");

        String[] residentnames = {"Avery Chen", "Bea Rivera", "Cam Patel"};
        for (int i = 0; i < residentnames.length; i++) {
            insertProfile("residents", residentnames[i]);
        }

        LocalDate today = LocalDate.now(clock);
        insertShift(organizerid, "Plaza cleanup", "Foley Square plaza", Borough.MANHATTAN,
                today.plusDays(2), LocalTime.of(9, 0), LocalTime.of(12, 0), 4, 4500);
        insertShift(organizerid, "Tree bed weeding", "Prospect Park, Grand Army Plaza entrance", Borough.BROOKLYN,
                today.plusDays(3), LocalTime.of(10, 0), LocalTime.of(13, 0), 3, 5000);
        insertShift(organizerid, "Community garden prep", "Corona community garden", Borough.QUEENS,
                today.plusDays(5), LocalTime.of(13, 0), LocalTime.of(16, 0), 5, 4000);
        insertShift(organizerid, "Library book sort", "Mott Haven library annex", Borough.BRONX,
                today.plusDays(6), LocalTime.of(14, 0), LocalTime.of(17, 0), 2, 3600);
    }

    //table is always one of the two names above, never user input
    private long insertProfile(String table, String displayname) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO " + table + " (display_name) VALUES (?)", new String[]{"id"});
            ps.setString(1, displayname);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    private void insertShift(long organizerid, String task, String worksite, Borough borough, LocalDate shiftdate,
                             LocalTime starttime, LocalTime endtime, int capacity, int paycents) {
        jdbc.update("INSERT INTO shifts (organizer_id, task, worksite, borough, shift_date, start_time,"
                        + " end_time, capacity, pay_cents) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                organizerid, task, worksite, borough.name(), shiftdate, starttime, endtime, capacity, paycents);
    }
}
