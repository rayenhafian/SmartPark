package com.smartpark.parking.service;

import com.smartpark.parking.dto.*;
import com.smartpark.parking.entity.*;
import com.smartpark.parking.exception.*;
import com.smartpark.parking.repository.ParkingRepository;
import com.smartpark.parking.repository.ParkingSpotRepository;
import com.smartpark.parking.security.AccessChecker;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Catalogue des parkings, recherche et disponibilité (US04, US05, US12). */
@Service
public class ParkingService {

    private static final double KM_PER_DEGREE = 111.2;
    private static final double EARTH_RADIUS_KM = 6371;

    private final ParkingRepository parkings;
    private final ParkingSpotRepository spots;
    private final PeriodRules periods;
    private final AccessChecker access;

    public ParkingService(ParkingRepository parkings, ParkingSpotRepository spots, PeriodRules periods,
                          AccessChecker access) {
        this.parkings = parkings;
        this.spots = spots;
        this.periods = periods;
        this.access = access;
    }

    // ------------------------------------------------------------------ Recherche

    /** Avec lat et lng : triés par distance. Un conducteur ne voit que les parkings actifs. */
    @Transactional(readOnly = true)
    public Page<ParkingResponse> search(Double lat, Double lng, double radiusKm, String city, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("page : 0 ou plus ; size : de 1 à 100");
        }
        boolean all = access.isAdmin();
        String cityFilter = city == null || city.isBlank() ? null : city.trim();
        if (lat == null && lng == null) {
            return parkings.search(all, cityFilter, PageRequest.of(page, size, Sort.by("name")))
                    .map(p -> ParkingResponse.from(p, null));
        }
        if (lat == null || lng == null || !(Math.abs(lat) <= 90) || !(Math.abs(lng) <= 180)
                || !(radiusKm > 0 && radiusKm <= 100)) {
            throw new BadRequestException("lat (-90 à 90) et lng (-180 à 180) vont ensemble ; radiusKm : 100 maximum");
        }
        double dLat = radiusKm / KM_PER_DEGREE;
        double dLng = dLat / Math.max(Math.cos(Math.toRadians(lat)), 0.01);
        record Near(Parking parking, double km) {}
        List<Near> near = parkings.searchInBox(all, cityFilter, lat - dLat, lat + dLat, lng - dLng, lng + dLng).stream()
                .map(p -> new Near(p, distanceKm(lat, lng, p.getLatitude(), p.getLongitude())))
                .filter(n -> n.km() <= radiusKm)
                .sorted(Comparator.comparingDouble(Near::km))
                .toList();
        List<ParkingResponse> content = near.stream().skip((long) page * size).limit(size)
                .map(n -> ParkingResponse.from(n.parking(), Math.round(n.km() * 100) / 100.0)).toList();
        return new PageImpl<>(content, PageRequest.of(page, size), near.size());
    }

    /** Formule de haversine. */
    static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double a = Math.pow(Math.sin(Math.toRadians(lat2 - lat1) / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(Math.toRadians(lng2 - lng1) / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(Math.min(1, a)));
    }

    @Transactional(readOnly = true)
    public ParkingResponse get(String id) {
        return ParkingResponse.from(find(id), null);
    }

    /** Sans dates : l'heure qui vient. */
    @Transactional(readOnly = true)
    public AvailabilityResponse availability(String id, LocalDateTime start, LocalDateTime end) {
        LocalDateTime from = start == null ? periods.now().withNano(0) : start;
        LocalDateTime to = end == null ? from.plusHours(1) : end;
        periods.check(from, to);
        Parking p = find(id);
        boolean open = p.isActive() && p.isOpenDuring(from, to);
        List<ParkingSpot> free = open
                ? spots.findAvailable(id, from, to, periods.isImmediate(from), periods.now()) : List.of();
        Map<SpotType, Long> byType = new EnumMap<>(SpotType.class);
        for (SpotType type : SpotType.values()) {
            byType.put(type, free.stream().filter(s -> s.getType() == type).count());
        }
        return new AvailabilityResponse(id, from, to, open, p.getTotalCapacity(), free.size(), byType,
                spots.lastSensorUpdate(id));
    }

    // ------------------------------------------------------------------ Administration

    @Transactional
    public ParkingResponse create(ParkingRequest req) {
        Parking p = new Parking();
        apply(p, req);
        return ParkingResponse.from(parkings.save(p), null);
    }

    @Transactional
    public ParkingResponse update(String id, ParkingRequest req) {
        Parking p = lock(id);
        long existing = spots.countByParkingId(id);
        if (req.totalCapacity() < existing) {
            throw new ConflictException("Capacité inférieure au nombre de places existantes (" + existing + ")");
        }
        apply(p, req);
        return ParkingResponse.from(p, null);
    }

    @Transactional
    public ParkingResponse setActive(String id, boolean active) {
        Parking p = lock(id);
        p.setActive(active);
        return ParkingResponse.from(p, null);
    }

    private void apply(Parking p, ParkingRequest req) {
        checkOpeningHours(req.openingHours());
        if (parkings.existsByNameIgnoreCaseAndCityIgnoreCaseAndIdNot(req.name().trim(), req.city().trim(), p.getId())) {
            throw new ConflictException("Un parking porte déjà ce nom dans cette ville");
        }
        p.setName(req.name().trim());
        p.setAddress(req.address().trim());
        p.setCity(req.city().trim());
        p.setLatitude(req.latitude());
        p.setLongitude(req.longitude());
        p.setTotalCapacity(req.totalCapacity());
        p.getOpeningHours().clear();
        req.openingHours().forEach(h -> p.getOpeningHours()
                .add(new OpeningHours(h.dayOfWeek(), h.openTime(), h.closeTime(), h.closed())));
        p.getTariffs().clear();
        req.tariffs().forEach(t -> p.getTariffs()
                .add(new Tariff(t.label().trim(), t.pricePerHour(), t.dailyMaxPrice(), t.currency())));
        p.getAttributes().clear();
        if (req.attributes() != null) {
            req.attributes().forEach((k, v) -> {
                if (v != null) {
                    p.getAttributes().put(k, v);
                }
            });
        }
    }

    /** Un jour absent est un jour fermé. */
    private static void checkOpeningHours(List<OpeningHoursDto> hours) {
        Set<DayOfWeek> days = hours.stream().map(OpeningHoursDto::dayOfWeek).collect(Collectors.toSet());
        if (days.size() != hours.size()) {
            throw new BadRequestException("openingHours : un seul horaire par jour");
        }
        for (OpeningHoursDto h : hours) {
            if (!h.closed() && (h.openTime() == null || h.closeTime() == null || !h.closeTime().isAfter(h.openTime()))) {
                throw new BadRequestException("openingHours : closeTime doit être postérieure à openTime (" + h.dayOfWeek() + ")");
            }
        }
    }

    public Parking find(String id) {
        return parkings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Parking introuvable"));
    }

    public Parking lock(String id) {
        return parkings.lockById(id).orElseThrow(() -> new ResourceNotFoundException("Parking introuvable"));
    }
}
