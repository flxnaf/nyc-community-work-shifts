package dev.flxnaf.communityshifts.service;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

import dev.flxnaf.communityshifts.domain.Organizer;
import dev.flxnaf.communityshifts.domain.Resident;

@Service
public class ProfileService {
    private static final RowMapper<Resident> RESIDENT_ROW =
            (rs, rownum) -> new Resident(rs.getLong("id"), rs.getString("display_name"));
    private static final RowMapper<Organizer> ORGANIZER_ROW =
            (rs, rownum) -> new Organizer(rs.getLong("id"), rs.getString("display_name"));

    private final JdbcTemplate jdbc;

    public ProfileService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Resident> listResidents() {
        return jdbc.query("SELECT id, display_name FROM residents ORDER BY id", RESIDENT_ROW);
    }

    public List<Organizer> listOrganizers() {
        return jdbc.query("SELECT id, display_name FROM organizers ORDER BY id", ORGANIZER_ROW);
    }

    public Optional<Resident> findResident(long id) {
        List<Resident> found = jdbc.query("SELECT id, display_name FROM residents WHERE id = ?", RESIDENT_ROW, id);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(found.get(0));
    }

    public Optional<Organizer> findOrganizer(long id) {
        List<Organizer> found = jdbc.query("SELECT id, display_name FROM organizers WHERE id = ?", ORGANIZER_ROW, id);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(found.get(0));
    }
}
