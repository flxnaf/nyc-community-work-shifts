package dev.flxnaf.communityshifts;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BrowserFlowTest {
    @Autowired
    private MockMvc mvc;

    @Test
    void protectsRolePagesAndSwitchesProfilesInTheSameSession() throws Exception {
        mvc.perform(get("/shifts")).andExpect(redirectedUrl("/profiles"));
        mvc.perform(get("/profiles")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Resident Alex")));

        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/profiles/select").session(session).param("role", "RESIDENT").param("profileId", "1"))
                .andExpect(redirectedUrl("/shifts"));
        mvc.perform(get("/shifts").session(session).param("borough", "QUEENS"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Filter shifts")));
        mvc.perform(get("/my-shifts").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Track your bookings")));
        mvc.perform(post("/organizer/signups/2/complete").session(session))
                .andExpect(redirectedUrl("/profiles"));

        mvc.perform(post("/profiles/select").session(session).param("role", "ORGANIZER").param("profileId", "1"))
                .andExpect(redirectedUrl("/organizer/shifts"));
        mvc.perform(get("/organizer/shifts").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Post a shift")));
        mvc.perform(get("/organizer/shifts/1/roster").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Shift roster")));
        mvc.perform(post("/shifts/1/book").session(session)).andExpect(redirectedUrl("/profiles"));
    }

    @Test
    void rejectsAnInvalidProfileAndRendersTheInvalidPostForm() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/profiles/select").session(session).param("role", "ORGANIZER").param("profileId", "100"))
                .andExpect(redirectedUrl("/profiles"));
        mvc.perform(get("/organizer/shifts").session(session)).andExpect(redirectedUrl("/profiles"));

        mvc.perform(post("/profiles/select").session(session).param("role", "ORGANIZER").param("profileId", "1"))
                .andExpect(redirectedUrl("/organizer/shifts"));
        mvc.perform(post("/organizer/shifts").session(session)
                        .param("task", "Park cleanup").param("worksite", "Queensbridge Park")
                        .param("borough", "QUEENS").param("shiftDate", "not-a-date")
                        .param("startTime", "10:00").param("endTime", "12:00")
                        .param("capacity", "2").param("pay", "20.00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter a task, worksite, borough")))
                .andExpect(content().string(containsString("Park cleanup")));
    }
}
