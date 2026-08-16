package com.openmesh.vpn;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openmesh.vpn.application.ports.EmailSenderPort;
import com.openmesh.vpn.domain.user.Email;
import com.openmesh.vpn.infrastructure.persistence.AuditEventJpaRepository;
import com.openmesh.vpn.infrastructure.persistence.AuditLogEntity;
import com.openmesh.vpn.infrastructure.persistence.DeviceEntity;
import com.openmesh.vpn.infrastructure.persistence.DeviceJpaRepository;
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

import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestPropertySource(properties = {
        "openmesh.rate-limit.auth-max-per-minute=1000",
        "openmesh.rate-limit.api-max-per-minute=1000"
})
class DeviceManagementIT extends AbstractIntegrationTest {

    private static final String KEY_A = "tC6PqQ4cWxp10PTayWWT0hiFmSJQ4sxjBmGx4QGXekE=";
    private static final String KEY_B = "tC6PqQ4cWxp10PTayWWT0hiFmSJQ4sxjBmGx4QGXeyE=";

    private static String tokenA;
    private static String tokenB;
    private static UUID deviceIdA;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DeviceJpaRepository deviceRepository;

    @Autowired
    private AuditEventJpaRepository auditRepository;

    @Autowired
    private FakeEmailSender fakeEmailSender;

    @Test
    @Order(1)
    void registerAndLoginTwoUsers() throws Exception {
        registerAndVerify("alice-dev@example.com", "AliceDev");
        tokenA = loginAccessToken("alice-dev@example.com");

        registerAndVerify("bob-dev@example.com", "BobDev");
        tokenB = loginAccessToken("bob-dev@example.com");
    }

    @Test
    @Order(2)
    void createDeviceReturnsActiveRecord() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/devices")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deviceBody("phone", "android", KEY_A)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("phone"))
                .andExpect(jsonPath("$.platform").value("android"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.revokedAt").value(org.hamcrest.Matchers.nullValue()))
                .andReturn();

        deviceIdA = UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    @Order(3)
    void duplicatePublicKeyIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/devices")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deviceBody("tablet", "ios", KEY_A)))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(4)
    void userCannotReadAnotherUsersDevice() throws Exception {
        mockMvc.perform(get("/api/v1/devices/" + deviceIdA)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
    }

    @Test
    @Order(5)
    void userCannotRevokeAnotherUsersDevice() throws Exception {
        mockMvc.perform(delete("/api/v1/devices/" + deviceIdA)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        DeviceEntity stillActive = deviceRepository.findById(deviceIdA).orElseThrow();
        assertThat(stillActive.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    @Order(6)
    void listOnlyReturnsOwnDevices() throws Exception {
        MvcResult bobCreate = mockMvc.perform(post("/api/v1/devices")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deviceBody("laptop", "linux", KEY_B)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID bobDeviceId = UUID.fromString(objectMapper.readTree(
                bobCreate.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(get("/api/v1/devices")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(deviceIdA.toString()));

        mockMvc.perform(get("/api/v1/devices")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(bobDeviceId.toString()));
    }

    @Test
    @Order(7)
    void revokeOwnDevicePersistsRevokedState() throws Exception {
        mockMvc.perform(delete("/api/v1/devices/" + deviceIdA)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        DeviceEntity revoked = deviceRepository.findById(deviceIdA).orElseThrow();
        assertThat(revoked.getStatus()).isEqualTo("REVOKED");
        assertThat(revoked.getRevokedAt()).isNotNull();
    }

    @Test
    @Order(8)
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/devices")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/devices/" + deviceIdA)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/devices/" + deviceIdA)).andExpect(status().isUnauthorized());
    }

    @Test
    @Order(9)
    void malformedPublicKeyIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/devices")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deviceBody("phone", "android", "invalid-key")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(10)
    void deviceLifecycleIsAudited() {
        assertThat(auditRepository.findAll().stream()
                .map(AuditLogEntity::getAction)
                .anyMatch(a -> a.equals("DEVICE_CREATED"))).isTrue();
        assertThat(auditRepository.findAll().stream().anyMatch(e ->
                e.getAction().equals("DEVICE_REVOKED")
                        && e.getResourceType().equals("DEVICE")
                        && deviceIdA.equals(e.getResourceId()))).isTrue();
    }

    private void registerAndVerify(String email, String displayName) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"CorrectH0rse\",\"displayName\":\"%s\"}"
                                .formatted(email, displayName)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\"}".formatted(fakeEmailSender.verificationToken(email))))
                .andExpect(status().isNoContent());
    }

    private String loginAccessToken(String email) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"CorrectH0rse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        String refreshCookie = login.getResponse().getCookie("refresh_token").getValue();

        MvcResult refresh = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new MockCookie("refresh_token", refreshCookie)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(refresh.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    private static String deviceBody(String name, String platform, String publicKey) {
        return "{\"name\":\"%s\",\"platform\":\"%s\",\"publicKey\":\"%s\"}"
                .formatted(name, platform, publicKey);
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

        private final CopyOnWriteArrayList<String[]> tokens = new CopyOnWriteArrayList<>();

        @Override
        public void sendEmailVerification(Email to, String verificationToken) {
            tokens.add(new String[]{to.value(), verificationToken});
        }

        @Override
        public void sendPasswordReset(Email to, String resetToken) {
            // not used
        }

        String verificationToken(String email) {
            for (int i = tokens.size() - 1; i >= 0; i--) {
                if (tokens.get(i)[0].equals(email)) {
                    return tokens.get(i)[1];
                }
            }
            return null;
        }
    }
}