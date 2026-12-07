package ma.sanaa.pulseops.platform;

public record ChaosSettings(boolean enabled, int latencyMs, double errorRate) {

    public static ChaosSettings off() {
        return new ChaosSettings(false, 0, 0.0);
    }

    public void validate() {
        if (latencyMs < 0 || latencyMs > 10_000) {
            throw new IllegalArgumentException("latencyMs must be between 0 and 10000");
        }
        if (Double.isNaN(errorRate) || errorRate < 0.0 || errorRate > 1.0) {
            throw new IllegalArgumentException("errorRate must be between 0 and 1");
        }
    }
}
