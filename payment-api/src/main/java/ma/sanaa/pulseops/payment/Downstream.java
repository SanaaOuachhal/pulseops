package ma.sanaa.pulseops.payment;

import java.math.BigDecimal;

record FraudCheck(String paymentId, BigDecimal amount, String currency, String cardToken, String merchantId) {
}

record FraudDecision(String decision, String reason, int score) {
}

record LedgerPost(String paymentId, BigDecimal amount, String currency, String merchantId, String type) {
}

record LedgerReceipt(String entryId, String paymentId, String type, String status) {
}

interface FraudClient {
    FraudDecision check(FraudCheck check);
}

interface LedgerClient {
    LedgerReceipt post(LedgerPost post);
}

class DownstreamException extends RuntimeException {
    private final String service;
    private final int status;

    DownstreamException(String service, int status, String message) {
        super(message);
        this.service = service;
        this.status = status;
    }

    String service() {
        return service;
    }

    int status() {
        return status;
    }
}

class PaymentFailedException extends RuntimeException {
    private final Payment payment;

    PaymentFailedException(Payment payment) {
        super(payment.failure() == null ? "payment failed" : payment.failure());
        this.payment = payment;
    }

    Payment payment() {
        return payment;
    }
}

class NotFoundException extends RuntimeException {
    NotFoundException(String paymentId) {
        super("No payment " + paymentId);
    }
}
