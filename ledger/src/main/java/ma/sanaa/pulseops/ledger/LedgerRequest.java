package ma.sanaa.pulseops.ledger;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record LedgerRequest(
        @NotBlank String paymentId,
        @NotNull @Positive BigDecimal amount,
        @NotBlank String currency,
        @NotBlank String merchantId,
        @NotBlank @Pattern(regexp = "CAPTURE|HOLD") String type
) {
}
