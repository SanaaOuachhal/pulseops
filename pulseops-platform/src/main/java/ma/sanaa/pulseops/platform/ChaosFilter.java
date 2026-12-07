package ma.sanaa.pulseops.platform;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Injects latency and HTTP 503s on business routes. Chaos and control endpoints stay
 * reachable so the panel can still turn a fault off.
 */
public class ChaosFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ChaosFilter.class);

    private final ChaosState state;
    private final ChaosProperties properties;

    public ChaosFilter(ChaosState state, ChaosProperties properties) {
        this.state = state;
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator")
                || path.startsWith("/api/chaos")
                || path.startsWith("/api/control");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        ChaosSettings settings = state.get();
        if (!settings.enabled()) {
            chain.doFilter(request, response);
            return;
        }

        if (settings.latencyMs() > 0) {
            long jitter = Math.round(settings.latencyMs() * 0.1 * ThreadLocalRandom.current().nextDouble());
            sleep(settings.latencyMs() + jitter);
            log.info("chaos.injected_latency service={} path={} latencyMs={} traceId={}",
                    properties.getServiceName(), request.getRequestURI(), settings.latencyMs() + jitter, Traces.traceId());
        }

        if (settings.errorRate() > 0 && ThreadLocalRandom.current().nextDouble() < settings.errorRate()) {
            log.warn("chaos.injected_error service={} path={} errorRate={} traceId={}",
                    properties.getServiceName(), request.getRequestURI(), settings.errorRate(), Traces.traceId());
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"chaos-injected\",\"service\":\""
                    + properties.getServiceName() + "\",\"traceId\":\"" + Traces.traceId() + "\"}");
            return;
        }

        chain.doFilter(request, response);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
