package com.smartpark.parking.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Parking (doc 5.3.2). Jamais supprimé : il est désactivé, car des réservations y font référence. */
@Entity
@Table(name = "parking",
        uniqueConstraints = @UniqueConstraint(name = "uk_parking_name_city", columnNames = {"name", "city"}),
        indexes = {@Index(name = "idx_parking_city", columnList = "city"),
                @Index(name = "idx_parking_location", columnList = "latitude, longitude")})
public class Parking {

    /** Identifiant texte : c'est le parkingId enregistré par MS4. */
    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 200)
    private String address;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(nullable = false)
    private int totalCapacity;

    @ElementCollection
    @CollectionTable(name = "parking_opening_hours", joinColumns = @JoinColumn(name = "parking_id"))
    private List<OpeningHours> openingHours = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "parking_tariff", joinColumns = @JoinColumn(name = "parking_id"))
    @OrderColumn(name = "tariff_order")
    private List<Tariff> tariffs = new ArrayList<>();

    /** Attributs évolutifs (couvert, hauteur maximale...) sans changer le schéma. */
    @ElementCollection
    @CollectionTable(name = "parking_attribute", joinColumns = @JoinColumn(name = "parking_id"))
    @MapKeyColumn(name = "name", length = 50)
    @Column(name = "attribute_value", length = 200)
    private Map<String, String> attributes = new HashMap<>();

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    /** La période entière est dans les horaires, y compris si elle passe minuit. */
    public boolean isOpenDuring(LocalDateTime start, LocalDateTime end) {
        for (LocalDate day = start.toLocalDate(); day.atStartOfDay().isBefore(end); day = day.plusDays(1)) {
            LocalDate d = day;
            LocalTime from = d.equals(start.toLocalDate()) ? start.toLocalTime() : LocalTime.MIN;
            LocalTime to = d.equals(end.toLocalDate()) ? end.toLocalTime() : null;
            if (openingHours.stream().noneMatch(h -> h.getDayOfWeek() == d.getDayOfWeek() && h.covers(from, to))) {
                return false;
            }
        }
        return true;
    }

    /** Tarif dont le libellé est le type de la place (ex. ELECTRIC), sinon le premier tarif du parking. */
    public Tariff tariffFor(SpotType type) {
        return tariffs.stream().filter(t -> t.getLabel().equalsIgnoreCase(type.name())).findFirst()
                .orElseGet(() -> tariffs.get(0));
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public int getTotalCapacity() { return totalCapacity; }
    public void setTotalCapacity(int totalCapacity) { this.totalCapacity = totalCapacity; }
    public List<OpeningHours> getOpeningHours() { return openingHours; }
    public List<Tariff> getTariffs() { return tariffs; }
    public Map<String, String> getAttributes() { return attributes; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
