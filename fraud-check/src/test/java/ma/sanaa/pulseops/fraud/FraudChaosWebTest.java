package ma.sanaa.pulseops.fraud;

import ma.sanaa.pulseops.platform.ChaosState;
import ma.sanaa.pulseops.platform.ChaosSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FraudChaosWebTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ChaosState chaos;

    @AfterEach
    void resetChaos() {
        chaos.update(ChaosSettings.off());
    }

    @Test
    void approvesThroughHttpWhenChaosIsOff() throws Exception {
        mvc.perform(post("/api/checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("80.00", "tok_live_4242")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("APPROVE"));
    }

    @Test
    void injectedErrorRateReturns503AndLeavesTheControlPlaneUp() throws Exception {
        mvc.perform(put("/api/chaos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"latencyMs\":0,\"errorRate\":1}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("80.00", "tok_live_4242")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("chaos-injected"))
                .andExpect(jsonPath("$.service").value("fraud-check"));

        mvc.perform(put("/api/chaos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false,\"latencyMs\":0,\"errorRate\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void rejectsChaosSettingsOutsideTheAllowedRange() throws Exception {
        mvc.perform(put("/api/chaos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"latencyMs\":-5,\"errorRate\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid"));
    }

    @Test
    void rejectsACheckMissingTheInstrument() throws Exception {
        mvc.perform(post("/api/checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentId":"pay-1","amount":10,"currency":"MAD","cardToken":"","merchantId":"mch_atlas"}
                                """))
                .andExpect(status().isBadRequest());
    }

    private static String body(String amount, String token) {
        return """
                {"paymentId":"pay-1","amount":%s,"currency":"MAD","cardToken":"%s","merchantId":"mch_atlas"}
                """.formatted(amount, token);
    }
}
