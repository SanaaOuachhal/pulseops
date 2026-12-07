package ma.sanaa.pulseops.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
class RestClients {

    @Bean
    FraudClient fraudClient(ObjectProvider<RestClient.Builder> builders,
                            @Value("${pulseops.clients.fraud-base-url}") String baseUrl) {
        return new RestFraudClient(client(builders, baseUrl));
    }

    @Bean
    LedgerClient ledgerClient(ObjectProvider<RestClient.Builder> builders,
                              @Value("${pulseops.clients.ledger-base-url}") String baseUrl) {
        return new RestLedgerClient(client(builders, baseUrl));
    }

    private static RestClient client(ObjectProvider<RestClient.Builder> builders, String baseUrl) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(8));
        return builders.getObject().baseUrl(baseUrl).requestFactory(factory).build();
    }
}

class RestFraudClient implements FraudClient {

    private static final Logger log = LoggerFactory.getLogger(RestFraudClient.class);
    private final RestClient http;

    RestFraudClient(RestClient http) {
        this.http = http;
    }

    @Override
    public FraudDecision check(FraudCheck check) {
        try {
            FraudDecision decision = http.post()
                    .uri("/api/checks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(check)
                    .retrieve()
                    .body(FraudDecision.class);
            if (decision == null || decision.decision() == null) {
                throw new DownstreamException("fraud-check", 502, "empty fraud response");
            }
            return decision;
        } catch (RestClientResponseException ex) {
            log.warn("fraud.downstream status={} paymentId={}", ex.getStatusCode().value(), check.paymentId());
            throw new DownstreamException("fraud-check", ex.getStatusCode().value(),
                    "fraud-check returned HTTP " + ex.getStatusCode().value());
        } catch (RestClientException ex) {
            throw new DownstreamException("fraud-check", 502, "fraud-check unreachable");
        }
    }
}

class RestLedgerClient implements LedgerClient {

    private static final Logger log = LoggerFactory.getLogger(RestLedgerClient.class);
    private final RestClient http;

    RestLedgerClient(RestClient http) {
        this.http = http;
    }

    @Override
    public LedgerReceipt post(LedgerPost post) {
        try {
            LedgerReceipt receipt = http.post()
                    .uri("/api/entries")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(post)
                    .retrieve()
                    .body(LedgerReceipt.class);
            if (receipt == null || receipt.entryId() == null) {
                throw new DownstreamException("ledger", 502, "empty ledger response");
            }
            return receipt;
        } catch (RestClientResponseException ex) {
            log.warn("ledger.downstream status={} paymentId={}", ex.getStatusCode().value(), post.paymentId());
            throw new DownstreamException("ledger", ex.getStatusCode().value(),
                    "ledger returned HTTP " + ex.getStatusCode().value());
        } catch (RestClientException ex) {
            throw new DownstreamException("ledger", 502, "ledger unreachable");
        }
    }
}
