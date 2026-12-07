package ma.sanaa.pulseops.ledger;

import java.math.BigDecimal;
import java.time.Instant;

public record LedgerEntry(
        String entryId,
        String paymentId,
        BigDecimal amount,
        String currency,
        String merchantId,
        String type,
        String status,
        Instant postedAt
) {
}
