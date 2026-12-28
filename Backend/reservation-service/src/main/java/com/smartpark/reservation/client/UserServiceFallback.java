package com.smartpark.reservation.client;

import com.smartpark.reservation.exception.DriverRejectedException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/** En cas de panne de MS1, le conducteur n'est JAMAIS considéré comme valide par défaut. */
@Component
class UserServiceFallback implements FallbackFactory<UserServiceClient> {

    @Override
    public UserServiceClient create(Throwable cause) {
        return keycloakId -> {
            throw switch (FallbackErrors.status(cause)) {
                case 404 -> new DriverRejectedException("Profil conducteur inexistant : créer le profil avant de réserver");
                case 401, 403 -> new DriverRejectedException("Conducteur refusé");
                default -> FallbackErrors.unavailable("Service utilisateur", cause);
            };
        };
    }
}
