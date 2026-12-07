package ma.sanaa.pulseops.payment;

import ma.sanaa.pulseops.platform.ChaosSettings;
import ma.sanaa.pulseops.platform.ChaosState;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PaymentFlowTest {

    private static final MockWebServer fraud = new MockWebServer();
    private static final MockWebServer ledger = new MockWebServer();
    private static final AtomicInteger fraudCalls = new AtomicInteger();
    private static final AtomicInteger ledgerCalls = new AtomicInteger();
    private static final AtomicBoolean failFraud = new AtomicBoolean();

    static {
        fraud.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                if (request.getPath().contains("/api/chaos")) {
                    return json(200, request.getBody().readUtf8());
                }
                fraudCalls.incrementAndGet();
                if (failFraud.get()) {
                    return json(503, "{\"error\":\"chaos-injected\",\"service\":\"fraud-check\"}");
                }
                String body = request.getBody().readUtf8();
                if (body.contains("tok_stolen")) {
                    return json(200, "{\"decision\":\"DECLINE\",\"reason\":\"stolen-instrument\",\"score\":99}");
                }
                return json(200, "{\"decision\":\"APPROVE\",\"reason\":\"within-policy\",\"score\":7}");
            }
        });
        ledger.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                if (request.getPath().contains("/api/chaos")) {
                    return json(200, request.getBody().readUtf8());
                }
                ledgerCalls.incrementAndGet();
                return json(200, """
                        {"entryId":"entry-1","paymentId":"pay","type":"CAPTURE","status":"POSTED"}
                        """);
            }
        });
        try {
            fraud.start();
            ledger.start();
        } catch (IOException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @DynamicPropertySource
    static void downstream(DynamicPropertyRegistry registry) {
        registry.add("pulseops.clients.fraud-base-url", () -> base(fraud));
        registry.add("pulseops.clients.ledger-base-url", () -> base(ledger));
        registry.add("pulseops.load.self-base-url", () -> "http://127.0.0.1:9");
    }

    @Autowired
    ChaosState chaos;

    @Autowired
    TestRestTemplate http;

    @BeforeEach
    void setUp() {
        fraudCalls.set(0);
        ledgerCalls.set(0);
        failFraud.set(false);
    }

    @AfterEach
    void resetChaos() {
        chaos.update(ChaosSettings.off());
    }

    @AfterAll
    static void shutdown() throws IOException {
        fraud.shutdown();
        ledger.shutdown();
    }

    @Test
    void approvedChargeIsCapturedAndPosted() {
        ResponseEntity<Payment> response = post(payment("tok_live_4242", "120.00"));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo("CAPTURED");
        assertThat(response.getBody().ledgerEntryId()).isEqualTo("entry-1");
        assertThat(fraudCalls.get()).isEqualTo(1);
        assertThat(ledgerCalls.get()).isEqualTo(1);

        ResponseEntity<Payment> fetched = http.getForEntity("/api/payments/" + response.getBody().paymentId(), Payment.class);
        assertThat(fetched.getBody()).isNotNull();
        assertThat(fetched.getBody().status()).isEqualTo("CAPTURED");
    }

    @Test
    void stolenInstrumentIsDeclinedWithoutALedgerPost() {
        ResponseEntity<Payment> response = post(payment("tok_stolen_9", "40.00"));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo("DECLINED");
        assertThat(ledgerCalls.get()).isZero();
    }

    @Test
    void downstream503BecomesA502AndAFailedPayment() {
        failFraud.set(true);

        ResponseEntity<Payment> response = post(payment("tok_live_4242", "80.00"));

        assertThat(response.getStatusCode().value()).isEqualTo(502);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo("FAILED");
        assertThat(response.getBody().failure()).contains("fraud-check");
        assertThat(ledgerCalls.get()).isZero();
    }

    @Test
    void chaosOnTheEntrypointFailsClosedBeforeDownstream() {
        chaos.update(new ChaosSettings(true, 0, 1.0));

        ResponseEntity<String> response = http.exchange(
                "/api/payments", HttpMethod.POST, entity(payment("tok_live_4242", "20.00")), String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(fraudCalls.get()).isZero();
    }

    @Test
    void controlPlaneForwardsChaosToFraudCheck() {
        ResponseEntity<ChaosSettings> response = http.exchange(
                "/api/control/chaos/fraud-check",
                HttpMethod.PUT,
                entity("{\"enabled\":true,\"latencyMs\":250,\"errorRate\":0.2}"),
                ChaosSettings.class);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().latencyMs()).isEqualTo(250);
        assertThat(response.getBody().enabled()).isTrue();
    }

    @Test
    void rejectsAnUnknownCurrency() {
        ResponseEntity<String> response = http.exchange(
                "/api/payments",
                HttpMethod.POST,
                entity(payment("tok_live_4242", "20.00").replace("MAD", "GBP")),
                String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }

    private ResponseEntity<Payment> post(String body) {
        return http.exchange("/api/payments", HttpMethod.POST, entity(body), Payment.class);
    }

    private static HttpEntity<String> entity(String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private static String payment(String token, String amount) {
        return """
                {"amount":%s,"currency":"MAD","cardToken":"%s","merchantId":"mch_atlas","description":"Cafe Clock"}
                """.formatted(amount, token);
    }

    private static String base(MockWebServer server) {
        String url = server.url("/").toString();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static MockResponse json(int code, String body) {
        return new MockResponse()
                .setResponseCode(code)
                .addHeader("Content-Type", "application/json")
                .setBody(body);
    }
}
