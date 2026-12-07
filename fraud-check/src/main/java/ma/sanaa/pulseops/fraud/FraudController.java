package ma.sanaa.pulseops.fraud;

import jakarta.validation.Valid;
import ma.sanaa.pulseops.platform.Traces;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/checks")
public class FraudController {

    private static final Logger log = LoggerFactory.getLogger(FraudController.class);

    private final FraudPolicy policy;

    public FraudController(FraudPolicy policy) {
        this.policy = policy;
    }

    @PostMapping
    public FraudResponse check(@Valid @RequestBody FraudRequest request) {
        FraudResponse decision = policy.evaluate(request);
        Traces.attr("fraud.decision", decision.decision());
        Traces.attr("fraud.reason", decision.reason());
        Traces.attr("fraud.score", decision.score());
        Traces.attr("pulseops.payment_id", request.paymentId());
        log.info("fraud.decision paymentId={} decision={} reason={} score={} traceId={}",
                request.paymentId(), decision.decision(), decision.reason(), decision.score(), Traces.traceId());
        return decision;
    }
}
