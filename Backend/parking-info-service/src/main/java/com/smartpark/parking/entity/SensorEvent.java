package com.smartpark.parking.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Mesure reçue d'un capteur : traçabilité et détection des doublons (eventId). Conservée 30 jours. */
@Entity
@Table(name = "sensor_event", indexes = @Index(name = "idx_sensor_received", columnList = "receivedAt"))
public class SensorEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64, updatable = false)
    private String eventId;

    @Column(nullable = false, length = 36)
    private String parkingId;

    @Column(nullable = false, length = 36)
    private String spotId;

    @Column(nullable = false)
    private boolean occupied;

    @Column(nullable = false)
    private LocalDateTime sensorTimestamp;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private SensorSource source;

    @Column(nullable = false)
    private LocalDateTime receivedAt;

    protected SensorEvent() {}

    public SensorEvent(String eventId, String parkingId, String spotId, boolean occupied,
                       LocalDateTime sensorTimestamp, SensorSource source, LocalDateTime receivedAt) {
        this.eventId = eventId;
        this.parkingId = parkingId;
        this.spotId = spotId;
        this.occupied = occupied;
        this.sensorTimestamp = sensorTimestamp;
        this.source = source;
        this.receivedAt = receivedAt;
    }

    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public String getParkingId() { return parkingId; }
    public String getSpotId() { return spotId; }
    public boolean isOccupied() { return occupied; }
    public LocalDateTime getSensorTimestamp() { return sensorTimestamp; }
    public SensorSource getSource() { return source; }
    public LocalDateTime getReceivedAt() { return receivedAt; }
}
