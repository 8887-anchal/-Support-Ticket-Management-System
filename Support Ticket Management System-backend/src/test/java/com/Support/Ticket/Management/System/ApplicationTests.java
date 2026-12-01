package com.Support.Ticket.Management.System;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import com.Support.Ticket.Management.System.Entity.AppRole;
import com.Support.Ticket.Management.System.Entity.AppUser;
import com.Support.Ticket.Management.System.Repository.UserRepository;
import com.Support.Ticket.Management.System.Security.RateLimitService;
import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApplicationTests {
    private static final String STRONG_PASSWORD = "TestPassword!2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RateLimitService rateLimitService;

    @BeforeEach
    void resetRateLimiter() {
        rateLimitService.resetAll();
    }

    @Test
    void contextLoads() {
    }

    @Test
    void allowsCorsPreflightFromVercelFrontend() throws Exception {
        mockMvc.perform(options("/api/auth/register")
                .header(HttpHeaders.ORIGIN, "https://support-ticket-management-system-drab.vercel.app")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "https://support-ticket-management-system-drab.vercel.app"));
    }

    @Test
    void rejectsWeakPasswordsOnRegistration() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Weak User\",\"email\":\"weak@example.com\",\"password\":\"password123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void enforcesAccountLockoutAfterRepeatedFailedLogins() throws Exception {
        register("lockout@example.com");
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"lockout@example.com\",\"password\":\"WrongPass!99\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"lockout@example.com\",\"password\":\"WrongPass!99\"}"))
                .andExpect(status().isLocked());
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"lockout@example.com\",\"password\":\"" + STRONG_PASSWORD + "\"}"))
                .andExpect(status().isLocked());
    }

    @Test
    void rotatesRefreshTokensAndDetectsReuse() throws Exception {
        MvcResult reg = registerResult("rotate@example.com");
        String accessToken = JsonPath.read(reg.getResponse().getContentAsString(), "$.token");
        String refreshToken1 = JsonPath.read(reg.getResponse().getContentAsString(), "$.refreshToken");

        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken1 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();
        String refreshToken2 = JsonPath.read(refreshed.getResponse().getContentAsString(), "$.refreshToken");

        // Reusing refreshToken1 triggers family revocation + bumps tokenVersion
        mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken1 + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken2 + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me")
                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changePasswordInvalidatesPreviousAccessToken() throws Exception {
        String oldToken = register("changepw@example.com");
        MvcResult changed = mockMvc.perform(post("/api/auth/change-password")
                .header("Authorization", "Bearer " + oldToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"" + STRONG_PASSWORD + "\",\"newPassword\":\"NewStrongPass!99\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        String newToken = JsonPath.read(changed.getResponse().getContentAsString(), "$.token");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());
    }

    @Test
    void usersCanOnlyViewTheirOwnTicketsAndCannotPerformAgentActions() throws Exception {
        String ownerToken = register("owner@example.com");
        String otherToken = register("other@example.com");

        MvcResult created = mockMvc.perform(post("/api/tickets")
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Cannot sign in\",\"description\":\"Login page fails\",\"category\":\"Account access\",\"priority\":\"HIGH\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.dueAt").isNotEmpty())
                .andReturn();
        Long ticketId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();

        mockMvc.perform(get("/api/tickets/{id}", ticketId).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tickets/{id}", ticketId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/agents").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tickets/export").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/tickets/{id}/assignment", ticketId)
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"agentId\":1}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"Secret attempt\",\"internalNote\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void agentsCanAssignUpdateStatusLogInternalNotesAndExportCsv() throws Exception {
        AppUser agent = ensureAgent("agent.lead@example.com", "Lead Agent");
        String agentToken = login("agent.lead@example.com", STRONG_PASSWORD);
        String customerToken = register("customer.flow@example.com");

        MvcResult created = mockMvc.perform(post("/api/tickets")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"=CMD|calc! 100% outage\",\"description\":\"Billing export broken\",\"category\":\"Billing\",\"priority\":\"URGENT\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Long ticketId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();

        MvcResult otherCreated = mockMvc.perform(post("/api/tickets")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Regular invoice question\",\"description\":\"Need receipt copy\",\"category\":\"Billing\",\"priority\":\"LOW\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Long otherTicketId = ((Number) JsonPath.read(otherCreated.getResponse().getContentAsString(), "$.id")).longValue();

        // Assign to agent
        mockMvc.perform(put("/api/tickets/{id}/assignment", ticketId)
                .header("Authorization", "Bearer " + agentToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"agentId\":" + agent.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedAgent.id").value(agent.getId()));

        // Add public reply and internal note
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                .header("Authorization", "Bearer " + agentToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"Investigating billing webhook\",\"internalNote\":false}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                .header("Authorization", "Bearer " + agentToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"Internal: check Stripe key\",\"internalNote\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.internalNote").value(true));

        // Customer only sees public comment; agent sees both
        mockMvc.perform(get("/api/tickets/{id}/comments", ticketId)
                .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].body").value("Investigating billing webhook"));
        mockMvc.perform(get("/api/tickets/{id}/comments", ticketId)
                .header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Wildcard search escaping: searching "%" matches literal "%" ticket, not non-percent tickets
        mockMvc.perform(get("/api/tickets").queryParam("q", "%")
                .header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + ticketId + ")]").exists())
                .andExpect(jsonPath("$.content[?(@.id == " + otherTicketId + ")]").doesNotExist());

        // Agent resolves ticket with resolution note; customer can no longer edit or delete it
        mockMvc.perform(put("/api/tickets/{id}", ticketId)
                .header("Authorization", "Bearer " + agentToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"=CMD|calc! 100% outage\",\"description\":\"Billing export broken\",\"category\":\"Billing\",\"priority\":\"URGENT\",\"status\":\"RESOLVED\",\"resolutionNote\":\"Rotated webhook secret\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty())
                .andExpect(jsonPath("$.resolutionNote").value("Rotated webhook secret"));

        mockMvc.perform(put("/api/tickets/{id}", ticketId)
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Edited\",\"description\":\"Edited\",\"category\":\"Billing\",\"priority\":\"LOW\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/tickets/{id}", ticketId)
                .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // Agent CSV export neutralizes leading '=' formula
        mockMvc.perform(get("/api/tickets/export")
                .header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString("text/csv")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("\"'=CMD|calc! 100% outage\"")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(not(containsString("Internal: check Stripe key"))));

        // Dashboard analytics
        mockMvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.byPriority.URGENT").exists())
                .andExpect(jsonPath("$.byCategory.Billing").exists());
    }

    private MvcResult registerResult(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test User\",\"email\":\"" + email + "\",\"password\":\"" + STRONG_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    private String register(String email) throws Exception {
        return JsonPath.read(registerResult(email).getResponse().getContentAsString(), "$.token");
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    private AppUser ensureAgent(String email, String name) {
        return users.findByEmailIgnoreCase(email).orElseGet(() -> {
            AppUser agent = new AppUser();
            agent.setName(name);
            agent.setEmail(email);
            agent.setPassword(passwordEncoder.encode(STRONG_PASSWORD));
            agent.setRole(AppRole.AGENT);
            return users.save(agent);
        });
    }
}
