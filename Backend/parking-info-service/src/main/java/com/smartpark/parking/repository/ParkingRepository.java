package com.smartpark.parking.repository;

import com.smartpark.parking.entity.Parking;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ParkingRepository extends JpaRepository<Parking, String> {

    /** Verrou de ligne : les blocages d'un même parking sont traités l'un après l'autre. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Parking p where p.id = :id")
    Optional<Parking> lockById(String id);

    boolean existsByNameIgnoreCaseAndCityIgnoreCaseAndIdNot(String name, String city, String id);

    long countByActiveTrue();

    @Query("""
            select p from Parking p
            where (:all = true or p.active = true) and (:city is null or lower(p.city) = lower(cast(:city as string)))""")
    Page<Parking> search(boolean all, String city, Pageable pageable);

    /** Présélection par rectangle (index latitude, longitude) ; la distance exacte est calculée ensuite. */
    @Query("""
            select p from Parking p
            where (:all = true or p.active = true) and (:city is null or lower(p.city) = lower(cast(:city as string)))
              and p.latitude between :latMin and :latMax and p.longitude between :lngMin and :lngMax""")
    List<Parking> searchInBox(boolean all, String city, double latMin, double latMax, double lngMin, double lngMax);
}
