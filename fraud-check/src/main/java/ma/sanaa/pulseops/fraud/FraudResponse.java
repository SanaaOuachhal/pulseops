package ma.sanaa.pulseops.fraud;

public record FraudResponse(String decision, String reason, int score) {
}
