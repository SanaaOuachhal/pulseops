package ma.sanaa.pulseops.ledger;

import jakarta.validation.Valid;
import ma.sanaa.pulseops.platform.Traces;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/entries")
public class LedgerController {

    private static final Logger log = LoggerFactory.getLogger(LedgerController.class);

    private final LedgerService ledger;

    public LedgerController(LedgerService ledger) {
        this.ledger = ledger;
    }

    @PostMapping
    public LedgerEntry post(@Valid @RequestBody LedgerRequest request) {
        LedgerEntry entry = ledger.post(request);
        Traces.attr("ledger.entry_id", entry.entryId());
        Traces.attr("ledger.type", entry.type());
        Traces.attr("pulseops.payment_id", entry.paymentId());
        log.info("ledger.posted entryId={} paymentId={} type={} amount={} currency={} traceId={}",
                entry.entryId(), entry.paymentId(), entry.type(), entry.amount(), entry.currency(), Traces.traceId());
        return entry;
    }

    @GetMapping("/{entryId}")
    public LedgerEntry get(@PathVariable String entryId) {
        return ledger.find(entryId).orElseThrow(() -> new NotFoundException(entryId));
    }

    @GetMapping
    public List<LedgerEntry> list(@RequestParam(required = false) String paymentId) {
        if (paymentId == null || paymentId.isBlank()) {
            return ledger.recent();
        }
        return ledger.findByPayment(paymentId);
    }
}
