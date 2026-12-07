package ma.sanaa.pulseops.payment;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentServiceTest {

    private final FakeFraud fraud = new FakeFraud();
    private final FakeLedger ledger = new FakeLedger();
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(fraud, ledger, new PaymentStore(), meters);
    }

    @Test
    void declineStopsBeforeTheLedger() {
        fraud.next = new FraudDecision("DECLINE", "stolen-instrument", 99);

        Payment payment = service.submit(request("tok_stolen_1"));

        assertThat(payment.status()).isEqualTo("DECLINED");
        assertThat(payment.ledgerEntryId()).isNull();
        assertThat(ledger.calls).isZero();
        assertThat(meters.counter("pulseops.payments", "outcome", "DECLINED").count()).isEqualTo(1);
    }

    @Test
    void approvalCapturesAndPosts() {
        fraud.next = new FraudDecision("APPROVE", "within-policy", 4);
        ledger.next = new LedgerReceipt("entry-1", "ignored", "CAPTURE", "POSTED");

        Payment payment = service.submit(request("tok_live_1"));

        assertThat(payment.status()).isEqualTo("CAPTURED");
        assertThat(payment.ledgerEntryId()).isEqualTo("entry-1");
        assertThat(ledger.calls).isEqualTo(1);
        assertThat(ledger.lastType).isEqualTo("CAPTURE");
    }

    @Test
    void reviewPostsAHold() {
        fraud.next = new FraudDecision("REVIEW", "amount-review-threshold", 72);
        ledger.next = new LedgerReceipt("entry-2", "ignored", "HOLD", "POSTED");

        Payment payment = service.submit(request("tok_live_1"));

        assertThat(payment.status()).isEqualTo("HELD");
        assertThat(ledger.lastType).isEqualTo("HOLD");
    }

    @Test
    void fraudOutageFailsThePaymentWithoutCallingTheLedger() {
        fraud.error = new DownstreamException("fraud-check", 503, "down");

        assertThatThrownBy(() -> service.submit(request("tok_live_1")))
                .isInstanceOf(PaymentFailedException.class)
                .extracting(ex -> ((PaymentFailedException) ex).payment().status())
                .isEqualTo("FAILED");
        assertThat(ledger.calls).isZero();
        assertThat(meters.counter("pulseops.payments", "outcome", "FAILED").count()).isEqualTo(1);
    }

    @Test
    void ledgerOutageFailsAfterTheDecision() {
        fraud.next = new FraudDecision("APPROVE", "within-policy", 1);
        ledger.error = new DownstreamException("ledger", 503, "down");

        assertThatThrownBy(() -> service.submit(request("tok_live_1")))
                .isInstanceOf(PaymentFailedException.class);
        assertThat(fraud.calls).isEqualTo(1);
        assertThat(ledger.calls).isEqualTo(1);
    }

    private static PaymentRequest request(String token) {
        return new PaymentRequest(new BigDecimal("120.00"), "MAD", token, "mch_atlas", "Cafe Clock");
    }

    private static final class FakeFraud implements FraudClient {
        FraudDecision next;
        DownstreamException error;
        int calls;

        @Override
        public FraudDecision check(FraudCheck check) {
            calls++;
            if (error != null) {
                throw error;
            }
            return next;
        }
    }

    private static final class FakeLedger implements LedgerClient {
        LedgerReceipt next;
        DownstreamException error;
        int calls;
        String lastType;

        @Override
        public LedgerReceipt post(LedgerPost post) {
            calls++;
            lastType = post.type();
            if (error != null) {
                throw error;
            }
            return next;
        }
    }
}
