package com.openmesh.vpn;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openmesh.vpn.application.ports.EmailSenderPort;
import com.openmesh.vpn.domain.user.Email;
import com.openmesh.vpn.infrastructure.persistence.AgentIdentityEntity;
import com.openmesh.vpn.infrastructure.persistence.AgentIdentityJpaRepository;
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
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestPropertySource(properties = {
        "openmesh.rate-limit.auth-max-per-minute=1000",
        "openmesh.rate-limit.api-max-per-minute=1000",
        "openmesh.admin.bootstrap-email=admin@agents.test",
        "openmesh.admin.bootstrap-password=AdminPassw0rd"
})
class AgentHeartbeatIT extends AbstractIntegrationTest {

    private static final String NODE_KEY = "tC6PqQ4cWxp10PTayWWT0hiFmSJQ4sxjBmGx4QGXelE=";
    private static final Pattern CREDENTIAL = Pattern.compile("^[0-9a-f]{64}$");

    private static String adminToken;
    private static String userToken;
    private static UUID nodeA;
    private static UUID nodeB;
    private static UUID agentIdA;
    private static String credentialA;
    private static UUID agentIdB;
    private static String credentialB;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private VpnServerJpaRepository nodeRepository;

    @Autowired
    private AgentIdentityJpaRepository agentRepository;

    @Autowired
    private AuditEventJpaRepository auditRepository;

    @Autowired
    private FakeEmailSender fakeEmailSender;

    @Test
    @Order(1)
    void loginAdminAndUser() throws Exception {
        adminToken = login("admin@agents.test", "AdminPassw0rd");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@agents.test\",\"password\":\"CorrectH0rse\",\"displayName\":\"Agent User\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\"}".formatted(fakeEmailSender.verificationToken("user@agents.test"))))
                .andExpect(status().isNoContent());
        userToken = login("user@agents.test", "CorrectH0rse");
    }

    @Test
    @Order(2)
    void adminCreatesTwoNodes() throws Exception {
        nodeA = createNode("edge-ams-02", "203.0.113.20:51820");
        nodeB = createNode("edge-fra-01", "203.0.113.21:51820");

        VpnServerEntity stored = nodeRepository.findById(nodeA).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo("PROVISIONING");
        assertThat(stored.getLastHeartbeatAt()).isNull();
    }

    @Test
    @Order(3)
    void plainUserCannotRegisterAgents() throws Exception {
        mockMvc.perform(post("/api/v1/nodes/" + nodeA + "/agents")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @Order(4)
    void registerAgentReturnsCredentialExactlyOnce() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/nodes/" + nodeA + "/agents")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.agentId").isNotEmpty())
                .andExpect(jsonPath("$.credential").isNotEmpty())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        agentIdA = UUID.fromString(json.get("agentId").asText());
        credentialA = json.get("credential").asText();
        assertThat(CREDENTIAL.matcher(credentialA).matches()).isTrue();
    }

    @Test
    @Order(5)
    void agentListResponseDoesNotExposeCredentialOrHash() throws Exception {
        mockMvc.perform(get("/api/v1/nodes/" + nodeA + "/agents")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(agentIdA.toString()))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].credential").doesNotExist())
                .andExpect(jsonPath("$[0].tokenHash").doesNotExist());
    }

    @Test
    @Order(6)
    void heartbeatPromotesProvisioningNodeToActive() throws Exception {
        mockMvc.perform(post("/api/v1/agent/heartbeat")
                        .header("Authorization", "Bearer " + credentialA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(nodeA)))
                .andExpect(status().isNoContent());

        VpnServerEntity node = nodeRepository.findById(nodeA).orElseThrow();
        assertThat(node.getStatus()).isEqualTo("ACTIVE");
        assertThat(node.getLastHeartbeatAt()).isNotNull();

        AgentIdentityEntity agent = agentRepository.findById(agentIdA).orElseThrow();
        assertThat(agent.getLastSeenAt()).isNotNull();

        assertThat(auditRepository.findAll().stream().anyMatch(e ->
                e.getAction().equals("AGENT_HEARTBEAT")
                        && e.getResourceType().equals("NODE")
                        && nodeA.equals(e.getResourceId()))).isTrue();
    }

    @Test
    @Order(7)
    void heartbeatWithMismatchedNodeIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/agent/heartbeat")
                        .header("Authorization", "Bearer " + credentialA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(nodeB)))
                .andExpect(status().isUnauthorized());

        assertThat(auditRepository.findAll().stream().anyMatch(e ->
                e.getAction().equals("AGENT_AUTH_FAILURE"))).isTrue();
    }

    @Test
    @Order(8)
    void heartbeatWithUnknownCredentialIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/agent/heartbeat")
                        .header("Authorization", "Bearer " + "deadbeef".repeat(8))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(nodeA)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(9)
    void heartbeatWithoutCredentialIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/agent/heartbeat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(nodeA)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(10)
    void revokeAgentThenHeartbeatIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/nodes/" + nodeA + "/agents/" + agentIdA + "/revoke")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/agent/heartbeat")
                        .header("Authorization", "Bearer " + credentialA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(nodeA)))
                .andExpect(status().isUnauthorized());

        AgentIdentityEntity revoked = agentRepository.findById(agentIdA).orElseThrow();
        assertThat(revoked.getStatus()).isEqualTo("REVOKED");
        assertThat(revoked.getRevokedAt()).isNotNull();
        assertThat(auditRepository.findAll().stream().anyMatch(e ->
                e.getAction().equals("AGENT_REVOKED"))).isTrue();
    }

    @Test
    @Order(11)
    void rotatedCredentialWorksWhileOldOneStaysRejected() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/nodes/" + nodeA + "/agents")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        agentIdB = UUID.fromString(json.get("agentId").asText());
        credentialB = json.get("credential").asText();
        assertThat(CREDENTIAL.matcher(credentialB).matches()).isTrue();
        assertThat(credentialB).isNotEqualTo(credentialA);

        mockMvc.perform(post("/api/v1/agent/heartbeat")
                        .header("Authorization", "Bearer " + credentialB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(nodeA)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/agent/heartbeat")
                        .header("Authorization", "Bearer " + credentialA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(nodeA)))
                .andExpect(status().isUnauthorized());

        List<AgentIdentityEntity> identities = agentRepository.findByNodeIdOrderByCreatedAtDesc(nodeA);
        assertThat(identities).hasSize(2);
        assertThat(identities.get(0).getId()).isEqualTo(agentIdB);
    }

    @Test
    @Order(12)
    void agentEndpointsRequireExistingNode() throws Exception {
        UUID missing = UUID.randomUUID();
        mockMvc.perform(post("/api/v1/nodes/" + missing + "/agents")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/nodes/" + missing + "/agents")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    private UUID createNode(String name, String endpoint) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/nodes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"name\":\"%s\",\"countryCode\":\"NL\",\"region\":\"ams\","
                                + "\"provider\":\"manual\",\"publicIp\":\"%s\",\"endpoint\":\"%s\","
                                + "\"publicKey\":\"%s\",\"subnetCidr\":\"10.100.0.0/16\"}")
                                .formatted(name, endpoint.split(":")[0], endpoint, NODE_KEY)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("id").asText());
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