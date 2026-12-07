package ma.sanaa.pulseops.fraud;

import java.math.BigDecimal;

/**
 * Deterministic rules so a trace is easy to explain. Business declines are successful
 * HTTP responses; availability errors come from the chaos filter, not from this policy.
 */
public final class FraudPolicy {

    static final BigDecimal REVIEW = new BigDecimal("5000");
    static final BigDecimal HARD_LIMIT = new BigDecimal("20000");

    public FraudResponse evaluate(FraudRequest request) {
        if (request.cardToken().startsWith("tok_stolen")) {
            return new FraudResponse("DECLINE", "stolen-instrument", 99);
        }
        if (request.amount().compareTo(HARD_LIMIT) > 0) {
            return new FraudResponse("DECLINE", "amount-hard-limit", 95);
        }
        if (request.amount().compareTo(REVIEW) > 0) {
            return new FraudResponse("REVIEW", "amount-review-threshold", 72);
        }
        int score = Math.floorMod(request.amount().intValue(), 30);
        return new FraudResponse("APPROVE", "within-policy", score);
    }
}
