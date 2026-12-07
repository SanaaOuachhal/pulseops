package ma.sanaa.pulseops.fraud;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record FraudRequest(
        @NotBlank String paymentId,
        @NotNull @Positive BigDecimal amount,
        @NotBlank String currency,
        @NotBlank String cardToken,
        @NotBlank String merchantId
) {
}
