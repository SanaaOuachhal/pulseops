package ma.sanaa.pulseops.payment;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class PaymentStore {

    private static final int MAX = 200;

    private final ConcurrentMap<String, Payment> payments = new ConcurrentHashMap<>();
    private final Deque<String> newestFirst = new ArrayDeque<>();

    public synchronized Payment save(Payment payment) {
        payments.put(payment.paymentId(), payment);
        newestFirst.addFirst(payment.paymentId());
        while (newestFirst.size() > MAX) {
            String evicted = newestFirst.removeLast();
            payments.remove(evicted);
        }
        return payment;
    }

    public Optional<Payment> find(String paymentId) {
        return Optional.ofNullable(payments.get(paymentId));
    }

    public synchronized List<Payment> recent() {
        List<Payment> result = new ArrayList<>();
        for (String id : newestFirst) {
            Payment payment = payments.get(id);
            if (payment != null) {
                result.add(payment);
            }
            if (result.size() == 20) {
                break;
            }
        }
        return result;
    }
}
