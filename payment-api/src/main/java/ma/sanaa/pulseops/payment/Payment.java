package ma.sanaa.pulseops.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record Payment(
        String paymentId,
        String status,
        BigDecimal amount,
        String currency,
        String merchantId,
        String description,
        String cardToken,
        FraudDecision fraud,
        String ledgerEntryId,
        String failure,
        String traceId,
        Instant createdAt
) {
}
