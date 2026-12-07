package ma.sanaa.pulseops.ledger;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LedgerServiceTest {

    private final LedgerService ledger = new LedgerService();

    @Test
    void postsAnEntryThatCanBeReadBack() {
        LedgerEntry entry = ledger.post(request("CAPTURE"));

        assertThat(entry.entryId()).isNotBlank();
        assertThat(entry.status()).isEqualTo("POSTED");
        assertThat(entry.postedAt()).isNotNull();
        assertThat(ledger.find(entry.entryId())).contains(entry);
        assertThat(ledger.findByPayment("pay-9")).containsExactly(entry);
    }

    @Test
    void listsNewestEntriesFirst() {
        ledger.post(request("HOLD"));
        LedgerEntry second = ledger.post(request("CAPTURE"));

        List<LedgerEntry> recent = ledger.recent();
        assertThat(recent).hasSize(2);
        assertThat(recent.get(0).entryId()).isEqualTo(second.entryId());
    }

    private static LedgerRequest request(String type) {
        return new LedgerRequest("pay-9", new BigDecimal("42.50"), "MAD", "mch_medina", type);
    }
}
