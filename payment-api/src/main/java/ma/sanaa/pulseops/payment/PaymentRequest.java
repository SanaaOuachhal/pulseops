package ma.sanaa.pulseops.payment;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PaymentRequest(
        @NotNull @Positive @DecimalMax("1000000") BigDecimal amount,
        @NotBlank @Pattern(regexp = "MAD|EUR|USD") String currency,
        @NotBlank @Size(max = 64) String cardToken,
        @NotBlank @Size(max = 64) String merchantId,
        @Size(max = 140) String description
) {
}
