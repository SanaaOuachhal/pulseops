package ma.sanaa.pulseops.payment;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService payments;
    private final PaymentStore store;

    public PaymentController(PaymentService payments, PaymentStore store) {
        this.payments = payments;
        this.store = store;
    }

    @PostMapping
    public Payment create(@Valid @RequestBody PaymentRequest request) {
        return payments.submit(request);
    }

    @GetMapping("/{paymentId}")
    public Payment get(@PathVariable String paymentId) {
        return store.find(paymentId).orElseThrow(() -> new NotFoundException(paymentId));
    }

    @GetMapping
    public List<Payment> recent() {
        return store.recent();
    }
}
