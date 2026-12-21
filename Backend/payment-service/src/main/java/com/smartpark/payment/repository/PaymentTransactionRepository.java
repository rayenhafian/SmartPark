package com.smartpark.payment.repository;

import com.smartpark.payment.entity.PaymentTransaction;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    Optional<PaymentTransaction> findByProviderReference(String providerReference);

    boolean existsByWebhookEventId(String webhookEventId);
}
