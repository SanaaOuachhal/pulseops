package ma.sanaa.pulseops.payment;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class LoadGeneratorTest {

    @Test
    void startSendsPaymentsUntilStopped() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(200));
            server.enqueue(new MockResponse().setResponseCode(200));
            server.enqueue(new MockResponse().setResponseCode(200));
            server.enqueue(new MockResponse().setResponseCode(200));
            server.start();

            String base = server.url("/").toString();
            if (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            LoadGenerator load = new LoadGenerator(base);
            load.start(20, 30);
            try {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (load.status().sent() < 1 && System.nanoTime() < deadline) {
                    Thread.sleep(50);
                }
            } finally {
                load.stop();
            }

            assertThat(load.status().running()).isFalse();
            assertThat(load.status().sent()).isGreaterThan(0);
            assertThat(server.takeRequest(1, TimeUnit.SECONDS)).isNotNull();
            assertThat(server.takeRequest().getPath()).isEqualTo("/api/payments");
        }
    }
}
