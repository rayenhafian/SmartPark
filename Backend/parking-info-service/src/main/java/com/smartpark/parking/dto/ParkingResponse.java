package com.smartpark.parking.dto;

import com.smartpark.parking.entity.Parking;
import java.util.List;
import java.util.Map;

/** distanceKm : seulement pour une recherche par position. */
public record ParkingResponse(String id, String name, String address, String city, double latitude, double longitude,
                              int totalCapacity, List<OpeningHoursDto> openingHours, List<TariffDto> tariffs,
                              Map<String, String> attributes, boolean active, Double distanceKm) {

    public static ParkingResponse from(Parking p, Double distanceKm) {
        return new ParkingResponse(p.getId(), p.getName(), p.getAddress(), p.getCity(), p.getLatitude(),
                p.getLongitude(), p.getTotalCapacity(),
                p.getOpeningHours().stream().map(OpeningHoursDto::from)
                        .sorted(java.util.Comparator.comparing(OpeningHoursDto::dayOfWeek)).toList(),
                p.getTariffs().stream().map(TariffDto::from).toList(), Map.copyOf(p.getAttributes()), p.isActive(),
                distanceKm);
    }
}
