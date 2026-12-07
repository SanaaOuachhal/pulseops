package ma.sanaa.pulseops.fraud;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class FraudPolicyTest {

    private final FraudPolicy policy = new FraudPolicy();

    @Test
    void approvesAnOrdinaryCafeCharge() {
        FraudResponse decision = policy.evaluate(request("120.00", "tok_live_4242"));
        assertThat(decision.decision()).isEqualTo("APPROVE");
        assertThat(decision.reason()).isEqualTo("within-policy");
    }

    @Test
    void reviewsAmountsAboveTheSoftThreshold() {
        FraudResponse decision = policy.evaluate(request("5000.01", "tok_live_4242"));
        assertThat(decision.decision()).isEqualTo("REVIEW");
        assertThat(decision.reason()).isEqualTo("amount-review-threshold");
    }

    @Test
    void keepsTheSoftThresholdItselfApproved() {
        assertThat(policy.evaluate(request("5000.00", "tok_live_4242")).decision()).isEqualTo("APPROVE");
    }

    @Test
    void declinesAmountsAboveTheHardLimit() {
        FraudResponse decision = policy.evaluate(request("20000.01", "tok_live_4242"));
        assertThat(decision.decision()).isEqualTo("DECLINE");
        assertThat(decision.reason()).isEqualTo("amount-hard-limit");
    }

    @Test
    void stolenInstrumentWinsOverTheAmountRules() {
        FraudResponse decision = policy.evaluate(request("10.00", "tok_stolen_999"));
        assertThat(decision.decision()).isEqualTo("DECLINE");
        assertThat(decision.reason()).isEqualTo("stolen-instrument");
        assertThat(decision.score()).isEqualTo(99);
    }

    private static FraudRequest request(String amount, String token) {
        return new FraudRequest("pay-1", new BigDecimal(amount), "MAD", token, "mch_atlas");
    }
}
