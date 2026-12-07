package ma.sanaa.pulseops.ledger;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class LedgerService {

    private final ConcurrentMap<String, LedgerEntry> entries = new ConcurrentHashMap<>();

    public LedgerEntry post(LedgerRequest request) {
        LedgerEntry entry = new LedgerEntry(
                UUID.randomUUID().toString(),
                request.paymentId(),
                request.amount(),
                request.currency(),
                request.merchantId(),
                request.type(),
                "POSTED",
                Instant.now()
        );
        entries.put(entry.entryId(), entry);
        return entry;
    }

    public Optional<LedgerEntry> find(String entryId) {
        return Optional.ofNullable(entries.get(entryId));
    }

    public List<LedgerEntry> findByPayment(String paymentId) {
        return entries.values().stream()
                .filter(entry -> entry.paymentId().equals(paymentId))
                .sorted(Comparator.comparing(LedgerEntry::postedAt))
                .toList();
    }

    public List<LedgerEntry> recent() {
        return entries.values().stream()
                .sorted(Comparator.comparing(LedgerEntry::postedAt).reversed())
                .limit(20)
                .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
    }
}
