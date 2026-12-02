package io.github.hamzajavadev.paymentwebhook.payment;

import io.github.hamzajavadev.paymentwebhook.error.ConflictException;
import io.github.hamzajavadev.paymentwebhook.error.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
@Transactional
public class PaymentService {

    private final PaymentRepository payments;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, Clock clock) {
        this.payments = payments;
        this.clock = clock;
    }

    public PaymentView create(CreatePaymentRequest request) {
        if (payments.existsByReference(request.reference())) {
            throw new ConflictException("Payment " + request.reference() + " already exists");
        }
        Payment payment = Payment.pending(request.reference(), request.amount(), request.currency(), clock.instant());
        return PaymentView.of(payments.save(payment));
    }

    @Transactional(readOnly = true)
    public PaymentView get(String reference) {
        return payments.findByReference(reference)
                .map(PaymentView::of)
                .orElseThrow(() -> new NotFoundException("Payment " + reference + " not found"));
    }
}
