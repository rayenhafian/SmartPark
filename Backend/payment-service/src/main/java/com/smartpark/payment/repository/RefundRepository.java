package com.smartpark.payment.repository;

import com.smartpark.payment.entity.Refund;
import com.smartpark.payment.entity.RefundStatus;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    /** Remboursements PENDING créés avant une date (évite de retenter une demande encore en cours). */
    List<Refund> findByStatusAndCreatedAtBefore(RefundStatus status, LocalDateTime before);
}
