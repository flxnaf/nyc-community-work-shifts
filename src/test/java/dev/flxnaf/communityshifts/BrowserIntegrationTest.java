package dev.flxnaf.communityshifts;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import dev.flxnaf.communityshifts.domain.Organizer;
import dev.flxnaf.communityshifts.domain.Resident;
import dev.flxnaf.communityshifts.domain.Shift;
import dev.flxnaf.communityshifts.service.BookingService;
import dev.flxnaf.communityshifts.service.ProfileService;
import dev.flxnaf.communityshifts.service.ShiftService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.ConfigurableWebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BrowserIntegrationTest {
    private static final String TASK = "Two-spot litter cleanup";

    @TempDir
    Path tempDirectory;

    @Test
    void runsTheTwoSpotDemoAndKeepsEarningsAfterRestart() throws Exception {
        try (var app = start()) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(app).build();
            ProfileService profiles = app.getBean(ProfileService.class);
            Organizer organizer = profiles.listOrganizers().get(0);
            List<Resident> residents = profiles.listResidents();
            Resident avery = residents.get(0);
            Resident bea = residents.get(1);
            Resident cam = residents.get(2);
            MockHttpSession organizerSession = select(mvc, "ORGANIZER", organizer.id(), "/organizer/shifts");
            String shiftDate = LocalDate.now(app.getBean(Clock.class)).plusDays(1).toString();

            mvc.perform(post("/organizer/shifts").session(organizerSession)
                            .param("task", TASK).param("worksite", "Union Square Park")
                            .param("borough", "MANHATTAN").param("shiftDate", shiftDate)
                            .param("startTime", "10:00").param("endTime", "13:00")
                            .param("capacity", "2").param("pay", "45.00"))
                    .andExpect(redirectedUrl("/organizer/shifts"))
                    .andExpect(flash().attribute("message", "Shift posted."));

            Shift shift = app.getBean(ShiftService.class).listOrganizerShifts(organizer.id()).stream()
                    .map(entry -> entry.shift()).filter(entry -> entry.task().equals(TASK))
                    .findFirst().orElseThrow();
            String roster = "/organizer/shifts/" + shift.id() + "/roster";
            mvc.perform(get(roster).session(organizerSession)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("No sign-ups to display.")));

            MockHttpSession averySession = select(mvc, "RESIDENT", avery.id(), "/shifts");
            MockHttpSession beaSession = select(mvc, "RESIDENT", bea.id(), "/shifts");
            MockHttpSession camSession = select(mvc, "RESIDENT", cam.id(), "/shifts");
            mvc.perform(get("/shifts").session(averySession).param("borough", "QUEENS"))
                    .andExpect(status().isOk()).andExpect(content().string(not(containsString(TASK))));
            mvc.perform(get("/shifts").session(camSession).param("borough", "MANHATTAN"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(TASK)))
                    .andExpect(content().string(containsString("$45.00 per shift")))
                    .andExpect(content().string(containsString("2 spots left")))
                    .andExpect(content().string(containsString("/shifts/" + shift.id() + "/book")));

            book(mvc, averySession, shift.id(), "Shift booked. You can find it in My shifts.");
            book(mvc, averySession, shift.id(), "You already booked this shift.");
            book(mvc, beaSession, shift.id(), "Shift booked. You can find it in My shifts.");
            book(mvc, camSession, shift.id(), "This shift is full.");
            mvc.perform(get("/shifts").session(camSession).param("borough", "MANHATTAN"))
                    .andExpect(status().isOk()).andExpect(content().string(not(containsString(TASK))));
            mvc.perform(get("/my-shifts").session(camSession)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString(TASK))));

            BookingService bookings = app.getBean(BookingService.class);
            long signupId = bookings.getResidentShifts(avery.id()).get(0).signupId();
            String complete = "/organizer/signups/" + signupId + "/complete";
            mvc.perform(post(complete).session(beaSession)).andExpect(redirectedUrl("/profiles"));
            mvc.perform(get(roster).session(organizerSession)).andExpect(status().isOk())
                    .andExpect(content().string(containsString(avery.displayName())))
                    .andExpect(content().string(containsString(bea.displayName())))
                    .andExpect(content().string(containsString(complete)));
            mvc.perform(get("/my-shifts").session(averySession)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("$0.00 simulated earnings")));
            mvc.perform(post(complete).session(organizerSession).param("shiftId", Long.toString(shift.id())))
                    .andExpect(redirectedUrl(roster)).andExpect(flash().attribute("message", "Sign-up marked complete."));
            mvc.perform(post(complete).session(organizerSession).param("shiftId", Long.toString(shift.id())))
                    .andExpect(redirectedUrl(roster)).andExpect(flash().attribute("message", "This sign-up is already complete."));
            mvc.perform(get("/my-shifts").session(averySession)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("$45.00 simulated earnings")));
            mvc.perform(get("/my-shifts").session(beaSession)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("$0.00 simulated earnings")));
        }

        try (var app = start()) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(app).build();
            ProfileService profiles = app.getBean(ProfileService.class);
            assertEquals(1, profiles.listOrganizers().size());
            assertEquals(3, profiles.listResidents().size());
            long organizerId = profiles.listOrganizers().get(0).id();
            assertEquals(5, app.getBean(ShiftService.class).listOrganizerShifts(organizerId).size());
            MockHttpSession session = select(mvc, "RESIDENT", profiles.listResidents().get(0).id(), "/shifts");
            mvc.perform(get("/my-shifts").session(session)).andExpect(status().isOk())
                    .andExpect(content().string(containsString(TASK)))
                    .andExpect(content().string(containsString("Completed")))
                    .andExpect(content().string(containsString("$45.00 simulated earnings")));
        }
    }

    private ConfigurableWebApplicationContext start() {
        return (ConfigurableWebApplicationContext) new SpringApplicationBuilder(CommunityShiftsApplication.class)
                .web(WebApplicationType.SERVLET)
                .run("--server.port=0", "--spring.datasource.url=jdbc:h2:file:" + tempDirectory.resolve("demo"));
    }

    private MockHttpSession select(MockMvc mvc, String role, long id, String destination) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/profiles/select").session(session).param("role", role).param("profileId", Long.toString(id)))
                .andExpect(redirectedUrl(destination));
        return session;
    }

    private void book(MockMvc mvc, MockHttpSession session, long shiftId, String message) throws Exception {
        mvc.perform(post("/shifts/{shiftId}/book", shiftId).session(session).param("borough", "MANHATTAN"))
                .andExpect(redirectedUrl("/shifts?borough=MANHATTAN"))
                .andExpect(flash().attribute("message", message));
    }
}
