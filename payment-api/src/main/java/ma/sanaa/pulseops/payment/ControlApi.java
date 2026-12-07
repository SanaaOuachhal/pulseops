package ma.sanaa.pulseops.payment;

import ma.sanaa.pulseops.platform.ChaosSettings;
import ma.sanaa.pulseops.platform.ChaosState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

record LoadCommand(int rps, int durationSeconds) {
    void validate() {
        if (rps < 1 || rps > 40) {
            throw new IllegalArgumentException("rps must be between 1 and 40");
        }
        if (durationSeconds < 10 || durationSeconds > 600) {
            throw new IllegalArgumentException("durationSeconds must be between 10 and 600");
        }
    }
}

record LoadStatus(
        boolean running,
        int targetRps,
        int durationSeconds,
        int sent,
        int succeeded,
        int failed,
        int dropped,
        Instant startedAt
) {
}

record ServiceChaosStatus(String service, boolean reachable, ChaosSettings chaos, String error) {
}

record ControlStatus(LoadStatus load, List<ServiceChaosStatus> services) {
}

@RestController
@RequestMapping("/api/control")
class ControlController {

    private static final Logger log = LoggerFactory.getLogger(ControlController.class);

    private final ChaosState localChaos;
    private final LoadGenerator load;
    private final RestClient http;
    private final String fraudBaseUrl;
    private final String ledgerBaseUrl;

    ControlController(ChaosState localChaos,
                      LoadGenerator load,
                      @Value("${pulseops.clients.fraud-base-url}") String fraudBaseUrl,
                      @Value("${pulseops.clients.ledger-base-url}") String ledgerBaseUrl) {
        this.localChaos = localChaos;
        this.load = load;
        this.fraudBaseUrl = trim(fraudBaseUrl);
        this.ledgerBaseUrl = trim(ledgerBaseUrl);
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(800)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @GetMapping("/status")
    ControlStatus status() {
        return new ControlStatus(load.status(), List.of(
                new ServiceChaosStatus("payment-api", true, localChaos.get(), null),
                probe("fraud-check", fraudBaseUrl),
                probe("ledger", ledgerBaseUrl)
        ));
    }

    @PutMapping("/chaos/{service}")
    ChaosSettings updateChaos(@PathVariable String service, @RequestBody ChaosSettings settings) {
        settings.validate();
        if ("payment-api".equals(service)) {
            log.info("chaos.updated service=payment-api enabled={} latencyMs={} errorRate={}",
                    settings.enabled(), settings.latencyMs(), settings.errorRate());
            return localChaos.update(settings);
        }
        String base = baseFor(service);
        ChaosSettings applied = http.put()
                .uri(base + "/api/chaos")
                .contentType(MediaType.APPLICATION_JSON)
                .body(settings)
                .retrieve()
                .body(ChaosSettings.class);
        log.info("chaos.updated service={} enabled={} latencyMs={} errorRate={}",
                service, settings.enabled(), settings.latencyMs(), settings.errorRate());
        return applied == null ? settings : applied;
    }

    @PostMapping("/load")
    LoadStatus startLoad(@RequestBody LoadCommand command) {
        command.validate();
        return load.start(command.rps(), command.durationSeconds());
    }

    @DeleteMapping("/load")
    LoadStatus stopLoad() {
        return load.stop();
    }

    private ServiceChaosStatus probe(String service, String baseUrl) {
        try {
            ChaosSettings settings = http.get().uri(baseUrl + "/api/chaos").retrieve().body(ChaosSettings.class);
            return new ServiceChaosStatus(service, true, settings == null ? ChaosSettings.off() : settings, null);
        } catch (RestClientException ex) {
            String message = ex.getMessage() == null ? "unreachable" : ex.getMessage();
            if (message.length() > 180) {
                message = message.substring(0, 180);
            }
            return new ServiceChaosStatus(service, false, ChaosSettings.off(), message);
        }
    }

    private String baseFor(String service) {
        return switch (service) {
            case "fraud-check" -> fraudBaseUrl;
            case "ledger" -> ledgerBaseUrl;
            default -> throw new IllegalArgumentException("Unknown service " + service);
        };
    }

    private static String trim(String url) {
        if (url.endsWith("/")) {
            return url.substring(0, url.length() - 1);
        }
        return url;
    }
}
