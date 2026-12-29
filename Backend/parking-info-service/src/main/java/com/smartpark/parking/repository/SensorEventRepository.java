package com.smartpark.parking.repository;

import com.smartpark.parking.entity.SensorEvent;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SensorEventRepository extends JpaRepository<SensorEvent, Long> {

    boolean existsByEventId(String eventId);

    @Modifying
    @Query("delete from SensorEvent e where e.receivedAt < :limit")
    int deleteReceivedBefore(LocalDateTime limit);
}
