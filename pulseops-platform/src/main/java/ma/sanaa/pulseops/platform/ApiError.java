package ma.sanaa.pulseops.platform;

public record ApiError(String error, String message, String traceId) {
}
