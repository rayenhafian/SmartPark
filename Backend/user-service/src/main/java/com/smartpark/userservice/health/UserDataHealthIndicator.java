package com.smartpark.userservice.health;

import com.smartpark.userservice.repository.UserProfileRepository;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * HealthIndicator personnalisé (composant "userData" dans /actuator/health).
 * Vérifie que MS1 peut réellement lire ses données métier dans user_db :
 * c'est exactement ce dont MS4 a besoin pour valider un conducteur.
 * Si la lecture échoue, MS1 passe DOWN et Eureka ne le propose plus aux autres services.
 */
@Component("userData")
public class UserDataHealthIndicator implements HealthIndicator {

    private final UserProfileRepository repository;

    public UserDataHealthIndicator(UserProfileRepository repository) {
        this.repository = repository;
    }

    @Override
    public Health health() {
        try {
            long total = repository.count();
            long active = repository.countByActiveTrue();
            return Health.up()
                    .withDetail("profiles", total)
                    .withDetail("activeProfiles", active)
                    .withDetail("driverValidation", "disponible")
                    .build();
        } catch (Exception e) {
            return Health.down()
                    .withDetail("driverValidation", "indisponible")
                    .withDetail("error", e.getClass().getSimpleName())
                    .build();
        }
    }
}
