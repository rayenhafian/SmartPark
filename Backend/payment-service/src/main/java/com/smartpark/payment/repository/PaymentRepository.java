package com.smartpark.payment.repository;

import com.smartpark.payment.entity.Payment;
import com.smartpark.payment.entity.PaymentStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByPaymentRef(String paymentRef);

    Optional<Payment> findByReservationRef(String reservationRef);

    boolean existsByPaymentRef(String paymentRef);

    Page<Payment> findByDriverKeycloakId(String driverKeycloakId, Pageable pageable);

    /** Paiements PENDING sans résultat depuis une date (tâche planifiée). */
    List<Payment> findByStatusAndCreatedAtBefore(PaymentStatus status, LocalDateTime before);

    /** Résultats enregistrés mais pas encore publiés dans RabbitMQ. */
    List<Payment> findByEventPublishedFalseAndStatusIn(List<PaymentStatus> statuses);
}
