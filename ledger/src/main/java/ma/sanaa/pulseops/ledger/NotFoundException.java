package ma.sanaa.pulseops.ledger;

public class NotFoundException extends RuntimeException {

    public NotFoundException(String entryId) {
        super("No ledger entry " + entryId);
    }
}
