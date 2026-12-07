package ma.sanaa.pulseops.platform;

import io.opentelemetry.api.trace.Span;

/**
 * Thin wrappers over the OpenTelemetry API. Without the Java agent the API is a no-op,
 * so unit tests stay hermetic and containers still record real spans.
 */
public final class Traces {

    private Traces() {
    }

    public static String traceId() {
        var context = Span.current().getSpanContext();
        return context.isValid() ? context.getTraceId() : "-";
    }

    public static void attr(String key, String value) {
        if (value != null) {
            Span.current().setAttribute(key, value);
        }
    }

    public static void attr(String key, long value) {
        Span.current().setAttribute(key, value);
    }
}
