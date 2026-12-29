package com.smartpark.parking.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "parking_spot", uniqueConstraints =
        @UniqueConstraint(name = "uk_spot_parking_number", columnNames = {"parking_id", "spot_number"}))
public class ParkingSpot {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parking_id", nullable = false, updatable = false)
    private Parking parking;

    @Column(name = "spot_number", nullable = false, length = 30)
    private String spotNumber;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private SpotType type = SpotType.STANDARD;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private SpotStatus status = SpotStatus.FREE;

    private LocalDateTime lastSensorUpdate;

    protected ParkingSpot() {}

    public ParkingSpot(Parking parking, String spotNumber, SpotType type) {
        this.parking = parking;
        this.spotNumber = spotNumber;
        this.type = type;
    }

    public String getId() { return id; }
    public Parking getParking() { return parking; }
    public String getSpotNumber() { return spotNumber; }
    public SpotType getType() { return type; }
    public void setType(SpotType type) { this.type = type; }
    public SpotStatus getStatus() { return status; }
    public void setStatus(SpotStatus status) { this.status = status; }
    public LocalDateTime getLastSensorUpdate() { return lastSensorUpdate; }
    public void setLastSensorUpdate(LocalDateTime lastSensorUpdate) { this.lastSensorUpdate = lastSensorUpdate; }
}
