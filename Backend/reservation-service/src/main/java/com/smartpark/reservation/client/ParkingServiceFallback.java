package com.smartpark.reservation.client;

import com.smartpark.reservation.exception.BadRequestException;
import com.smartpark.reservation.exception.ConflictException;
import com.smartpark.reservation.exception.ResourceNotFoundException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/** En cas de panne de MS3, une place n'est JAMAIS considérée comme bloquée ou confirmée par défaut. */
@Component
class ParkingServiceFallback implements FallbackFactory<ParkingServiceClient> {

    private static final String SERVICE = "Service parkings";

    @Override
    public ParkingServiceClient create(Throwable cause) {
        int status = FallbackErrors.status(cause);
        return new ParkingServiceClient() {
            @Override
            public HoldResponse hold(String parkingId, HoldRequest request) {
                throw switch (status) {
                    case 400 -> new BadRequestException(FallbackErrors.message(cause, "Période refusée par le parking"));
                    case 404 -> new ResourceNotFoundException(FallbackErrors.message(cause, "Parking introuvable"));
                    case 409 -> new ConflictException(FallbackErrors.message(cause, "Aucune place disponible"));
                    default -> FallbackErrors.unavailable(SERVICE, cause);
                };
            }

            /** 404 ou 409 : blocage expiré ou disparu, la réservation ne peut plus être confirmée. */
            @Override
            public void confirm(String holdId) {
                throw status == 404 || status == 409
                        ? new ConflictException("Blocage expiré avant confirmation")
                        : FallbackErrors.unavailable(SERVICE, cause);
            }

            /** 404 : le blocage n'existe plus, la place est déjà libre. */
            @Override
            public void release(String holdId) {
                if (status != 404) {
                    throw FallbackErrors.unavailable(SERVICE, cause);
                }
            }
        };
    }
}
