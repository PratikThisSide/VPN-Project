package com.openmesh.vpn;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openmesh.vpn.application.ports.EmailSenderPort;
import com.openmesh.vpn.domain.user.Email;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockCookie;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestPropertySource(properties = {
        "openmesh.rate-limit.auth-max-per-minute=1000",
        "openmesh.rate-limit.api-max-per-minute=1000"
})
class AuthFlowIT extends AbstractIntegrationTest {

    private static final String EMAIL = "alice@example.com";
    private static final String PASSWORD = "CorrectH0rse";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FakeEmailSender fakeEmailSender;

    @Test
    @Order(1)
    void registerCreatesUserSendsVerificationEmailAndReturnsProfile() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(EMAIL, PASSWORD, "Alice Test")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.displayName").value("Alice Test"))
                .andExpect(jsonPath("$.emailVerified").value(false))
                .andExpect(jsonPath("$.userId").isNotEmpty());

        assertThat(fakeEmailSender.verificationToken(EMAIL)).isNotBlank();
    }

    @Test
    @Order(2)
    void registerWithDuplicateEmailReturnsConflict() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(EMAIL, PASSWORD, "Alice Two")))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(3)
    void verifyEmailMarksAccountVerified() throws Exception {
        String token = fakeEmailSender.verificationToken(EMAIL);

        mockMvc.perform(post("/api/v1/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\"}".formatted(token)))
                .andExpect(status().isNoContent());

        String jwt = loginAccessToken(EMAIL, PASSWORD);
        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(jsonPath("$.emailVerified").value(true));
    }

    @Test
    @Order(4)
    void loginWithWrongPasswordReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"WrongPassw0rd\"}".formatted(EMAIL)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(5)
    void loginSetsHttpOnlyRefreshCookieAndReturnsAccessToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresIn").isNumber())
                .andExpect(cookie().exists("refresh_token"))
                .andExpect(cookie().httpOnly("refresh_token", true))
                .andExpect(cookie().secure("refresh_token", false))
                .andExpect(jsonPath("$.user.email").value(EMAIL))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(json.get("user").get("id").asText()).isNotEmpty();
        assertThat(result.getResponse().getCookie("refresh_token").getMaxAge()).isPositive();
    }

    @Test
    @Order(6)
    void meRequiresBearerToken() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(7)
    void meRejectsTamperedToken() throws Exception {
        String token = loginAccessToken(EMAIL, PASSWORD);
        String tampered = token.substring(0, token.length() - 4) + "abcd";

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(8)
    void updateProfileChangesDisplayName() throws Exception {
        String token = loginAccessToken(EMAIL, PASSWORD);

        mockMvc.perform(patch("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Alice Renamed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Alice Renamed"));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.displayName").value("Alice Renamed"));
    }

    @Test
    @Order(9)
    void refreshRotatesRefreshCookieAndReuseRevokesFamily() throws Exception {
        String token = loginAccessToken(EMAIL, PASSWORD);
        String refreshCookie = loginRefreshCookie(EMAIL, PASSWORD);

        MvcResult firstRefresh = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new MockCookie("refresh_token", refreshCookie)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(cookie().exists("refresh_token"))
                .andReturn();
        String rotated = objectMapper.readTree(firstRefresh.getResponse().getContentAsString())
                .get("accessToken").asText();
        assertThat(rotated).isNotEqualTo(token);

        String newCookie = firstRefresh.getResponse().getCookie("refresh_token").getValue();
        assertThat(newCookie).isNotEqualTo(refreshCookie);

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new MockCookie("refresh_token", newCookie)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new MockCookie("refresh_token", refreshCookie)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers
                        .containsString("token reuse")));
    }

    @Test
    @Order(10)
    void logoutInvalidatesRefreshTokenAndBlacklistsAccessJti() throws Exception {
        String token = loginAccessToken(EMAIL, PASSWORD);
        String refreshCookie = loginRefreshCookie(EMAIL, PASSWORD);

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + token)
                        .cookie(new MockCookie("refresh_token", refreshCookie)))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("refresh_token", 0));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new MockCookie("refresh_token", refreshCookie)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers
                        .containsString("token reuse")));
    }

    @Test
    @Order(11)
    void passwordResetRotatesPasswordAndOldPasswordStopsWorking() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password/reset-request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(EMAIL)))
                .andExpect(status().isAccepted());

        String resetToken = fakeEmailSender.resetToken(EMAIL);
        assertThat(resetToken).isNotBlank();

        mockMvc.perform(post("/api/v1/auth/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"newPassword\":\"BrandNewPass1\"}".formatted(resetToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(EMAIL, PASSWORD)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(EMAIL, "BrandNewPass1")))
                .andExpect(status().isOk());
    }

    @Test
    @Order(12)
    void adminEndpointForbiddenForPlainUser() throws Exception {
        String token = loginAccessToken(EMAIL, "BrandNewPass1");

        mockMvc.perform(get("/api/v1/admin/dashboard/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    private String loginAccessToken(String email, String password) throws Exception {
        String cookie = loginRefreshCookie(email, password);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new MockCookie("refresh_token", cookie)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    private String loginRefreshCookie(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getCookie("refresh_token").getValue();
    }

    private static MockCookie refreshCookie() {
        return new MockCookie("refresh_token", "placeholder");
    }

    private static String registerBody(String email, String password, String displayName) {
        return "{\"email\":\"%s\",\"password\":\"%s\",\"displayName\":\"%s\"}"
                .formatted(email, password, displayName);
    }

    private static String loginBody(String email, String password) {
        return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
    }

    @TestConfiguration
    static class EmailCaptureConfig {

        @Bean
        @Primary
        FakeEmailSender fakeEmailSender() {
            return new FakeEmailSender();
        }
    }

    static class FakeEmailSender implements EmailSenderPort {

        private final CopyOnWriteArrayList<String[]> verificationTokens = new CopyOnWriteArrayList<>();
        private final CopyOnWriteArrayList<String[]> resetTokens = new CopyOnWriteArrayList<>();

        @Override
        public void sendEmailVerification(Email to, String verificationToken) {
            verificationTokens.add(new String[]{to.value(), verificationToken});
        }

        @Override
        public void sendPasswordReset(Email to, String resetToken) {
            resetTokens.add(new String[]{to.value(), resetToken});
        }

        String verificationToken(String email) {
            return lastFor(verificationTokens, email);
        }

        String resetToken(String email) {
            return lastFor(resetTokens, email);
        }

        private static String lastFor(CopyOnWriteArrayList<String[]> entries, String email) {
            for (int i = entries.size() - 1; i >= 0; i--) {
                if (entries.get(i)[0].equals(email)) {
                    return entries.get(i)[1];
                }
            }
            return null;
        }
    }
}