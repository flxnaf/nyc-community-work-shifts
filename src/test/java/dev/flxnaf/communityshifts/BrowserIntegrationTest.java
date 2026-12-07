package dev.flxnaf.communityshifts;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import dev.flxnaf.communityshifts.web.ActingProfile;
import dev.flxnaf.communityshifts.web.BrowserServices;
import dev.flxnaf.communityshifts.web.BrowserServices.HistoryRow;
import dev.flxnaf.communityshifts.web.BrowserServices.RosterRow;
import dev.flxnaf.communityshifts.web.BrowserServices.ShiftListing;
import dev.flxnaf.communityshifts.web.BrowserServices.ShiftView;
import dev.flxnaf.communityshifts.web.ShiftForm;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static dev.flxnaf.communityshifts.web.ActingProfile.Role.ORGANIZER;
import static dev.flxnaf.communityshifts.web.ActingProfile.Role.RESIDENT;
import static dev.flxnaf.communityshifts.web.BrowserServices.BookingOutcome.BOOKED;
import static dev.flxnaf.communityshifts.web.BrowserServices.BookingOutcome.DUPLICATE;
import static dev.flxnaf.communityshifts.web.BrowserServices.BookingOutcome.FULL;
import static dev.flxnaf.communityshifts.web.BrowserServices.BookingOutcome.SHIFT_UNAVAILABLE;
import static dev.flxnaf.communityshifts.web.BrowserServices.CompletionOutcome.ALREADY_COMPLETED;
import static dev.flxnaf.communityshifts.web.BrowserServices.CompletionOutcome.COMPLETED;
import static dev.flxnaf.communityshifts.web.BrowserServices.CompletionOutcome.UNAVAILABLE;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BrowserIntegrationTest {
    private static final ActingProfile CITY = new ActingProfile(ORGANIZER, 51, "Demo Organizer");
    private static final ActingProfile RESIDENT_PROFILE = new ActingProfile(RESIDENT, 72, "Riley");
    private static final ShiftView CLEANUP = new ShiftView(91, "Park cleanup", "Queensbridge Park", "QUEENS",
            LocalDate.of(2030, 4, 23), LocalTime.of(10, 0), LocalTime.of(12, 0), 2050);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BrowserServices services;

    @Test
    void showsServiceDataFromPostingThroughCompletedEarnings() throws Exception {
        when(services.profiles(RESIDENT)).thenReturn(List.of(RESIDENT_PROFILE));
        when(services.profiles(ORGANIZER)).thenReturn(List.of(CITY));
        when(services.postedShifts(CITY.id())).thenReturn(List.of(new ShiftListing(CLEANUP, 2)));
        when(services.openShifts("QUEENS")).thenReturn(List.of(new ShiftListing(CLEANUP, 2)));
        when(services.book(RESIDENT_PROFILE.id(), CLEANUP.id())).thenReturn(BOOKED);
        when(services.roster(CITY.id(), CLEANUP.id())).thenReturn(Optional.of(List.of(
                new RosterRow(101, "Riley", BrowserServices.SignupStatus.BOOKED))));
        when(services.complete(CITY.id(), 101)).thenReturn(COMPLETED);
        when(services.history(RESIDENT_PROFILE.id())).thenReturn(
                List.of(new HistoryRow(CLEANUP, BrowserServices.SignupStatus.BOOKED, 0)),
                List.of(new HistoryRow(CLEANUP, BrowserServices.SignupStatus.COMPLETED, 2050)));

        mvc.perform(get("/profiles")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Riley")))
                .andExpect(content().string(containsString("Demo Organizer")));
        MockHttpSession organizer = select(CITY);
        mvc.perform(validPost(organizer)).andExpect(redirectedUrl("/organizer/shifts"))
                .andExpect(flash().attribute("message", "Shift posted."));
        ArgumentCaptor<ShiftForm> form = ArgumentCaptor.forClass(ShiftForm.class);
        verify(services).postShift(eq(CITY.id()), form.capture());
        assertEquals(2050, form.getValue().payCents());

        mvc.perform(get("/organizer/shifts").session(organizer)).andExpect(status().isOk())
                .andExpect(content().string(containsString("/organizer/shifts/91/roster")));
        MockHttpSession resident = select(RESIDENT_PROFILE);
        mvc.perform(get("/shifts").session(resident).param("borough", "QUEENS")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Queensbridge Park")))
                .andExpect(content().string(containsString("$20.50 per shift")))
                .andExpect(content().string(containsString("2 spots left")));
        mvc.perform(post("/shifts/91/book").session(resident).param("borough", "QUEENS"))
                .andExpect(redirectedUrl("/shifts?borough=QUEENS"))
                .andExpect(flash().attribute("message", "Shift booked. You can find it in My shifts."));
        mvc.perform(get("/my-shifts").session(resident)).andExpect(status().isOk())
                .andExpect(content().string(containsString("$0.00 simulated earnings")));

        mvc.perform(get("/organizer/shifts/91/roster").session(organizer)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Riley")))
                .andExpect(content().string(containsString("Mark complete")));
        mvc.perform(post("/organizer/signups/101/complete").session(organizer).param("shiftId", "91"))
                .andExpect(redirectedUrl("/organizer/shifts/91/roster"))
                .andExpect(flash().attribute("message", "Sign-up marked complete."));
        mvc.perform(get("/my-shifts").session(resident)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Completed")))
                .andExpect(content().string(containsString("$20.50 simulated earnings")));
    }

    @Test
    void rendersValidationAndRejectedBookingOrRosterResults() throws Exception {
        doThrow(new IllegalArgumentException("Shift has already started")).when(services)
                .postShift(eq(CITY.id()), any(ShiftForm.class));
        when(services.book(RESIDENT_PROFILE.id(), 91)).thenReturn(DUPLICATE, FULL, SHIFT_UNAVAILABLE);
        when(services.roster(CITY.id(), 91)).thenReturn(Optional.of(List.of()));
        when(services.roster(CITY.id(), 92)).thenReturn(Optional.empty());
        when(services.complete(CITY.id(), 101)).thenReturn(ALREADY_COMPLETED, UNAVAILABLE);

        MockHttpSession organizer = select(CITY);
        mvc.perform(validPost(organizer)).andExpect(status().isOk())
                .andExpect(content().string(containsString("make sure it starts in the future")))
                .andExpect(content().string(containsString("Queensbridge Park")));
        mvc.perform(get("/organizer/shifts/91/roster").session(organizer)).andExpect(status().isOk())
                .andExpect(content().string(containsString("No sign-ups to display.")));
        mvc.perform(get("/organizer/shifts/92/roster").session(organizer))
                .andExpect(redirectedUrl("/organizer/shifts"))
                .andExpect(flash().attribute("message", "This shift roster is unavailable."));
        mvc.perform(post("/organizer/signups/101/complete").session(organizer).param("shiftId", "91"))
                .andExpect(redirectedUrl("/organizer/shifts/91/roster"))
                .andExpect(flash().attribute("message", "This sign-up is already complete."));
        mvc.perform(post("/organizer/signups/101/complete").session(organizer).param("shiftId", "92"))
                .andExpect(redirectedUrl("/organizer/shifts"))
                .andExpect(flash().attribute("message", "This sign-up is unavailable."));

        MockHttpSession resident = select(RESIDENT_PROFILE);
        for (String message : List.of("You already booked this shift.", "This shift is full.",
                "This shift is no longer available.")) {
            mvc.perform(post("/shifts/91/book").session(resident)).andExpect(redirectedUrl("/shifts"))
                    .andExpect(flash().attribute("message", message));
        }
    }

    @Test
    void blocksRequestsWithoutTheRequiredSessionBeforeCallingServices() throws Exception {
        mvc.perform(post("/shifts/91/book").param("residentId", "72")).andExpect(redirectedUrl("/profiles"));
        mvc.perform(get("/organizer/shifts/91/roster").param("organizerId", "51"))
                .andExpect(redirectedUrl("/profiles"));
        mvc.perform(post("/organizer/signups/101/complete").param("organizerId", "51"))
                .andExpect(redirectedUrl("/profiles"));
        verifyNoInteractions(services);
    }

    private MockHttpSession select(ActingProfile profile) throws Exception {
        when(services.findProfile(profile.role(), profile.id())).thenReturn(Optional.of(profile));
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/profiles/select").session(session)
                        .param("role", profile.role().name()).param("profileId", Long.toString(profile.id())))
                .andExpect(redirectedUrl(profile.isResident() ? "/shifts" : "/organizer/shifts"));
        return session;
    }

    private MockHttpServletRequestBuilder validPost(MockHttpSession session) {
        return post("/organizer/shifts").session(session).param("task", CLEANUP.task())
                .param("worksite", CLEANUP.worksite()).param("borough", CLEANUP.borough())
                .param("shiftDate", CLEANUP.shiftDate().toString()).param("startTime", "10:00")
                .param("endTime", "12:00").param("capacity", "2").param("pay", "20.50");
    }
}
