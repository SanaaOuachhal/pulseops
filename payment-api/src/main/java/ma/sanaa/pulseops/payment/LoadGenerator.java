package ma.sanaa.pulseops.payment;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@Component
public class LoadGenerator {

    private static final Logger log = LoggerFactory.getLogger(LoadGenerator.class);
    private static final String[] MERCHANTS = {"mch_atlas", "mch_medina", "mch_corniche"};

    private final RestClient http;
    private final AtomicReference<ScheduledExecutorService> ticker = new AtomicReference<>();
    private final AtomicReference<ScheduledExecutorService> deadline = new AtomicReference<>();
    private final AtomicReference<ExecutorService> workers = new AtomicReference<>();
    private final AtomicInteger sent = new AtomicInteger();
    private final AtomicInteger succeeded = new AtomicInteger();
    private final AtomicInteger failed = new AtomicInteger();
    private final AtomicInteger dropped = new AtomicInteger();
    private final AtomicInteger inFlight = new AtomicInteger();

    private volatile boolean running;
    private volatile int targetRps;
    private volatile int durationSeconds;
    private volatile Instant startedAt;

    public LoadGenerator(@Value("${pulseops.load.self-base-url}") String selfBaseUrl) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(8));
        this.http = RestClient.builder().baseUrl(selfBaseUrl).requestFactory(factory).build();
    }

    public synchronized LoadStatus start(int rps, int durationSeconds) {
        stop();
        sent.set(0);
        succeeded.set(0);
        failed.set(0);
        dropped.set(0);
        this.targetRps = rps;
        this.durationSeconds = durationSeconds;
        this.startedAt = Instant.now();
        this.running = true;

        ScheduledExecutorService ticks = Executors.newSingleThreadScheduledExecutor(daemon("pulseops-load"));
        ScheduledExecutorService stopAt = Executors.newSingleThreadScheduledExecutor(daemon("pulseops-load-stop"));
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(16, Math.max(2, rps)), daemon("pulseops-load-worker"));
        ticker.set(ticks);
        deadline.set(stopAt);
        workers.set(pool);

        long periodMs = Math.max(1, 1000L / rps);
        ticks.scheduleAtFixedRate(this::tick, 0, periodMs, TimeUnit.MILLISECONDS);
        stopAt.schedule(this::stop, durationSeconds, TimeUnit.SECONDS);
        log.info("load.started rps={} durationSeconds={}", rps, durationSeconds);
        return status();
    }

    public synchronized LoadStatus stop() {
        boolean wasRunning = running;
        running = false;
        shutdown(ticker.getAndSet(null));
        shutdown(deadline.getAndSet(null));
        shutdown(workers.getAndSet(null));
        if (wasRunning) {
            log.info("load.stopped sent={} failed={}", sent.get(), failed.get());
        }
        return status();
    }

    public LoadStatus status() {
        return new LoadStatus(running, targetRps, durationSeconds, sent.get(), succeeded.get(), failed.get(), dropped.get(), startedAt);
    }

    @PreDestroy
    public void shutdownOnExit() {
        stop();
    }

    private void tick() {
        if (!running) {
            return;
        }
        ExecutorService pool = workers.get();
        if (pool == null) {
            return;
        }
        if (inFlight.get() >= Math.max(8, targetRps * 2)) {
            dropped.incrementAndGet();
            return;
        }
        try {
            pool.execute(this::sendOne);
        } catch (RejectedExecutionException ex) {
            dropped.incrementAndGet();
        }
    }

    private void sendOne() {
        inFlight.incrementAndGet();
        try {
            http.post()
                    .uri("/api/payments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(nextRequest())
                    .retrieve()
                    .toBodilessEntity();
            sent.incrementAndGet();
            succeeded.incrementAndGet();
        } catch (RestClientResponseException ex) {
            sent.incrementAndGet();
            failed.incrementAndGet();
        } catch (RuntimeException ex) {
            sent.incrementAndGet();
            failed.incrementAndGet();
        } finally {
            inFlight.decrementAndGet();
        }
    }

    private static PaymentRequest nextRequest() {
        double roll = ThreadLocalRandom.current().nextDouble();
        if (roll < 0.10) {
            return new PaymentRequest(new BigDecimal("18.00"), "MAD", "tok_stolen_load", "mch_medina", "loadgen decline");
        }
        if (roll < 0.25) {
            return new PaymentRequest(new BigDecimal("6400.00"), "MAD", "tok_live_load", "mch_atlas", "loadgen review");
        }
        int amount = 40 + ThreadLocalRandom.current().nextInt(360);
        String merchant = MERCHANTS[ThreadLocalRandom.current().nextInt(MERCHANTS.length)];
        return new PaymentRequest(BigDecimal.valueOf(amount), "MAD", "tok_live_load", merchant, "loadgen");
    }

    private static java.util.concurrent.ThreadFactory daemon(String name) {
        return runnable -> {
            Thread thread = new Thread(runnable, name);
            thread.setDaemon(true);
            return thread;
        };
    }

    private static void shutdown(ExecutorService executor) {
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
