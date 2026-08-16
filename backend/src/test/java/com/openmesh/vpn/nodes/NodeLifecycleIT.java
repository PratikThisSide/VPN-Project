package com.openmesh.vpn;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openmesh.vpn.application.ports.EmailSenderPort;
import com.openmesh.vpn.domain.user.Email;
import com.openmesh.vpn.infrastructure.persistence.AuditEventJpaRepository;
import com.openmesh.vpn.infrastructure.persistence.AuditLogEntity;
import com.openmesh.vpn.infrastructure.persistence.VpnServerEntity;
import com.openmesh.vpn.infrastructure.persistence.VpnServerJpaRepository;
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

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestPropertySource(properties = {
        "openmesh.rate-limit.auth-max-per-minute=1000",
        "openmesh.rate-limit.api-max-per-minute=1000",
        "openmesh.admin.bootstrap-email=admin@nodes.test",
        "openmesh.admin.bootstrap-password=AdminPassw0rd"
})
class NodeLifecycleIT extends AbstractIntegrationTest {

    private static final String NODE_KEY = "tC6PqQ4cWxp10PTayWWT0hiFmSJQ4sxjBmGx4QGXekE=";
    private static final String ENDPOINT = "203.0.113.10:51820";

    private static String adminToken;
    private static String userToken;
    private static UUID nodeId;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private VpnServerJpaRepository nodeRepository;

    @Autowired
    private AuditEventJpaRepository auditRepository;

    @Autowired
    private FakeEmailSender fakeEmailSender;

    @Test
    @Order(1)
    void loginAdminAndUser() throws Exception {
        adminToken = login("admin@nodes.test", "AdminPassw0rd");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@nodes.test\",\"password\":\"CorrectH0rse\",\"displayName\":\"Node User\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\"}".formatted(fakeEmailSender.verificationToken("user@nodes.test"))))
                .andExpect(status().isNoContent());
        userToken = login("user@nodes.test", "CorrectH0rse");
    }

    @Test
    @Order(2)
    void plainUserCannotManageNodes() throws Exception {
        mockMvc.perform(post("/api/v1/nodes")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeBody("edge-ams-01", ENDPOINT)))
                .andExpect(status().isForbidden());
    }

    @Test
    @Order(3)
    void adminCreatesProvisioningNode() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/nodes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeBody("edge-ams-01", ENDPOINT)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PROVISIONING"))
                .andExpect(jsonPath("$.name").value("edge-ams-01"))
                .andExpect(jsonPath("$.interfaceName").value("wg0"))
                .andExpect(jsonPath("$.capacityMaxPeers").value(250))
                .andReturn();
        nodeId = UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    @Order(4)
    void listAndGetReturnNode() throws Exception {
        mockMvc.perform(get("/api/v1/nodes")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/v1/nodes/" + nodeId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(nodeId.toString()));
    }

    @Test
    @Order(5)
    void duplicateEndpointIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/nodes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeBody("edge-fra-01", ENDPOINT)))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(6)
    void updateNodeChangesMutableFields() throws Exception {
        mockMvc.perform(patch("/api/v1/nodes/" + nodeId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"edge-ams-01-prod\",\"capacityMaxPeers\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("edge-ams-01-prod"))
                .andExpect(jsonPath("$.capacityMaxPeers").value(500))
                .andExpect(jsonPath("$.publicKey").value(NODE_KEY));

        VpnServerEntity stored = nodeRepository.findById(nodeId).orElseThrow();
        assertThat(stored.getName()).isEqualTo("edge-ams-01-prod");
        assertThat(stored.getCapacityMaxPeers()).isEqualTo(500);
    }

    @Test
    @Order(7)
    void lifecycleTransitionsFollowTheStateMachine() throws Exception {
        assertThatStatusAfterAction("ACTIVATE", "ACTIVE");
        assertThatStatusAfterAction("DRAIN", "DRAINING");
        assertThatStatusAfterAction("OFFLINE", "OFFLINE");
        assertThatStatusAfterAction("ACTIVATE", "ACTIVE");
        assertThatStatusAfterAction("DECOMMISSION", "DECOMMISSIONED");
    }

    @Test
    @Order(8)
    void decommissionedNodeRejectsFurtherTransitions() throws Exception {
        mockMvc.perform(post("/api/v1/nodes/" + nodeId + "/actions/ACTIVATE")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(9)
    void unknownActionIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/nodes/" + nodeId + "/actions/FLY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(10)
    void invalidCountryCodeIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/nodes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"bad\",\"countryCode\":\"NLx\",\"region\":\"x\","
                                + "\"provider\":\"manual\",\"publicIp\":\"203.0.113.11\","
                                + "\"endpoint\":\"203.0.113.11:51820\","
                                + "\"publicKey\":\"" + NODE_KEY + "\",\"subnetCidr\":\"10.200.0.0/16\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(11)
    void missingNodeReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/nodes/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @Order(12)
    void nodeLifecycleIsAudited() {
        List<String> actions = auditRepository.findAll().stream()
                .map(AuditLogEntity::getAction)
                .filter(a -> a.startsWith("NODE_"))
                .toList();
        assertThat(actions).contains("NODE_CREATED", "NODE_UPDATED", "NODE_STATE_CHANGED",
                "NODE_DECOMMISSIONED");
    }

    private void assertThatStatusAfterAction(String action, String expectedStatus) throws Exception {
        mockMvc.perform(post("/api/v1/nodes/" + nodeId + "/actions/" + action)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(expectedStatus));
    }

    private String login(String email, String password) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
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

    private static String nodeBody(String name, String endpoint) {
        return ("{\"name\":\"%s\",\"countryCode\":\"NL\",\"region\":\"ams\",\"city\":\"Amsterdam\","
                + "\"provider\":\"manual\",\"publicIp\":\"%s\",\"endpoint\":\"%s\","
                + "\"publicKey\":\"%s\",\"subnetCidr\":\"10.100.0.0/16\"}")
                .formatted(name, "203.0.113.10", endpoint, NODE_KEY);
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