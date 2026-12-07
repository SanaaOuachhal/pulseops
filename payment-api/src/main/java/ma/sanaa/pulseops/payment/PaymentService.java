package ma.sanaa.pulseops.payment;

import io.micrometer.core.instrument.MeterRegistry;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.metrics.LongCounter;
import ma.sanaa.pulseops.platform.Traces;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final FraudClient fraudClient;
    private final LedgerClient ledgerClient;
    private static final AttributeKey<String> OUTCOME = AttributeKey.stringKey("outcome");

    private final PaymentStore store;
    private final MeterRegistry meters;
    private final LongCounter outcomes;

    public PaymentService(FraudClient fraudClient, LedgerClient ledgerClient, PaymentStore store, MeterRegistry meters) {
        this.fraudClient = fraudClient;
        this.ledgerClient = ledgerClient;
        this.store = store;
        this.meters = meters;
        this.outcomes = GlobalOpenTelemetry.getMeter("ma.sanaa.pulseops")
                .counterBuilder("pulseops.payments")
                .setDescription("Payment outcomes")
                .build();
    }

    public Payment submit(PaymentRequest request) {
        String paymentId = UUID.randomUUID().toString();
        Traces.attr("pulseops.payment_id", paymentId);
        Traces.attr("pulseops.merchant_id", request.merchantId());

        FraudDecision decision;
        try {
            decision = fraudClient.check(new FraudCheck(
                    paymentId, request.amount(), request.currency(), request.cardToken(), request.merchantId()));
        } catch (DownstreamException ex) {
            throw fail(paymentId, request, null, ex);
        }

        Traces.attr("fraud.decision", decision.decision());
        if ("DECLINE".equals(decision.decision())) {
            Payment payment = store.save(build(paymentId, request, "DECLINED", decision, null, null));
            outcome("DECLINED");
            log.info("payment.declined paymentId={} reason={} traceId={}", paymentId, decision.reason(), Traces.traceId());
            return payment;
        }

        String ledgerType = "REVIEW".equals(decision.decision()) ? "HOLD" : "CAPTURE";
        String status = "HOLD".equals(ledgerType) ? "HELD" : "CAPTURED";
        try {
            LedgerReceipt receipt = ledgerClient.post(new LedgerPost(
                    paymentId, request.amount(), request.currency(), request.merchantId(), ledgerType));
            Traces.attr("ledger.entry_id", receipt.entryId());
            Payment payment = store.save(build(paymentId, request, status, decision, receipt.entryId(), null));
            outcome(status);
            log.info("payment.completed paymentId={} outcome={} ledgerEntryId={} traceId={}",
                    paymentId, status, receipt.entryId(), Traces.traceId());
            return payment;
        } catch (DownstreamException ex) {
            throw fail(paymentId, request, decision, ex);
        }
    }

    private PaymentFailedException fail(String paymentId, PaymentRequest request, FraudDecision decision, DownstreamException ex) {
        String message = ex.service() + " returned HTTP " + ex.status();
        Payment payment = store.save(build(paymentId, request, "FAILED", decision, null, message));
        outcome("FAILED");
        Traces.attr("pulseops.outcome", "FAILED");
        log.error("payment.failed paymentId={} stage={} status={} traceId={}",
                paymentId, ex.service(), ex.status(), Traces.traceId());
        return new PaymentFailedException(payment);
    }

    private Payment build(String paymentId, PaymentRequest request, String status, FraudDecision decision,
                          String ledgerEntryId, String failure) {
        Traces.attr("pulseops.outcome", status);
        return new Payment(
                paymentId,
                status,
                request.amount(),
                request.currency(),
                request.merchantId(),
                request.description(),
                request.cardToken(),
                decision,
                ledgerEntryId,
                failure,
                Traces.traceId(),
                Instant.now()
        );
    }

    private void outcome(String outcome) {
        meters.counter("pulseops.payments", "outcome", outcome).increment();
        outcomes.add(1, Attributes.of(OUTCOME, outcome));
    }
}
