import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, of, throwError } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  Availability, CreateReservationRequest, CreateReservationResponse, Invoice, Page, Parking, Payment,
  QrCode, Reservation, ReservationStatus, UserProfile, UserProfileRequest, Vehicle, VehicleRequest,
} from './models';

const API = `${environment.gatewayUrl}/api`;

/** MS1 user-service : profils et véhicules (/api/users, /api/vehicles). */
@Injectable({ providedIn: 'root' })
export class UserApi {
  private readonly http = inject(HttpClient);

  /** Profil du conducteur connecté ; null s'il n'existe pas encore (404). */
  myProfile(keycloakId: string): Observable<UserProfile | null> {
    return this.http.get<UserProfile>(`${API}/users/keycloak/${keycloakId}`).pipe(
      catchError((e: HttpErrorResponse) => (e.status === 404 ? of(null) : throwError(() => e))),
    );
  }

  create(req: UserProfileRequest): Observable<UserProfile> {
    return this.http.post<UserProfile>(`${API}/users`, req);
  }

  update(id: number, req: UserProfileRequest): Observable<UserProfile> {
    return this.http.put<UserProfile>(`${API}/users/${id}`, req);
  }

  vehicles(userId: number): Observable<Vehicle[]> {
    return this.http.get<Vehicle[]>(`${API}/users/${userId}/vehicles`);
  }

  addVehicle(userId: number, req: VehicleRequest): Observable<Vehicle> {
    return this.http.post<Vehicle>(`${API}/users/${userId}/vehicles`, req);
  }

  deleteVehicle(vehicleId: number): Observable<void> {
    return this.http.delete<void>(`${API}/vehicles/${vehicleId}`);
  }

  // ----- administrateur -----
  all(page = 0, size = 20): Observable<Page<UserProfile>> {
    return this.http.get<Page<UserProfile>>(`${API}/users`, { params: { page, size, sort: 'id,desc' } });
  }

  setActive(id: number, active: boolean): Observable<UserProfile> {
    return this.http.patch<UserProfile>(`${API}/users/${id}/status`, { active });
  }
}

/** Parkings simulés, utilisés seulement si MS3 ne répond pas (voir environment.ts). */
const PARKINGS_SIMULES: Parking[] = [
  { id: 'parking-1', name: 'Parking Centre-ville', address: 'Avenue Habib Bourguiba', city: 'Tunis', totalCapacity: 5,
    tariffs: [{ label: 'Standard', pricePerHour: 3, currency: 'TND' }], simule: true },
  { id: 'parking-2', name: 'Parking Les Berges du Lac', address: 'Rue du Lac Biwa', city: 'Tunis', totalCapacity: 5,
    tariffs: [{ label: 'Standard', pricePerHour: 3, currency: 'TND' }], simule: true },
  { id: 'parking-3', name: 'Parking ESPRIT', address: 'Z.I. Chotrana II', city: 'Ariana', totalCapacity: 5,
    tariffs: [{ label: 'Standard', pricePerHour: 3, currency: 'TND' }], simule: true },
];

/** Accepte une page Spring ({ content: [...] }) ou un tableau simple. */
function versListe<T>(body: Page<T> | T[]): T[] {
  return Array.isArray(body) ? body : (body?.content ?? []);
}

/** MS3 parking-info-service : recherche et disponibilité (/api/parkings). */
@Injectable({ providedIn: 'root' })
export class ParkingApi {
  private readonly http = inject(HttpClient);

  search(city: string): Observable<Parking[]> {
    let params = new HttpParams().set('page', 0).set('size', 20);
    if (city.trim()) {
      params = params.set('city', city.trim());
    }
    return this.http.get<Page<Parking> | Parking[]>(`${API}/parkings`, { params }).pipe(
      map((body) => versListe(body)),
      catchError((e: HttpErrorResponse) => this.secours(e, city)),
    );
  }

  get(id: string): Observable<Parking> {
    return this.http.get<Parking>(`${API}/parkings/${id}`).pipe(
      catchError((e: HttpErrorResponse) => {
        const simule = PARKINGS_SIMULES.find((p) => p.id === id);
        return environment.parkingsSimulesSiMs3Absent && simule && this.ms3Absent(e) ? of(simule) : throwError(() => e);
      }),
    );
  }

  /** Nombre de places libres sur une période ; null si MS3 ne sait pas répondre. */
  availability(id: string, start: string, end: string): Observable<number | null> {
    return this.http.get<Availability>(`${API}/parkings/${id}/availability`, { params: { start, end } }).pipe(
      map((a) => a.availableSpots ?? a.available ?? null),
      catchError(() => of(null)),
    );
  }

  /** MS3 absent : la Gateway répond 503 (aucune instance dans Eureka), 404 ou 0 (rien sur le réseau). */
  private ms3Absent(e: HttpErrorResponse): boolean {
    return [0, 404, 500, 502, 503].includes(e.status);
  }

  private secours(e: HttpErrorResponse, city: string): Observable<Parking[]> {
    if (!environment.parkingsSimulesSiMs3Absent || !this.ms3Absent(e)) {
      return throwError(() => e);
    }
    const c = city.trim().toLowerCase();
    return of(PARKINGS_SIMULES.filter((p) => !c || p.city.toLowerCase().includes(c)));
  }
}

/** MS4 reservation-service (/api/reservations). */
@Injectable({ providedIn: 'root' })
export class ReservationApi {
  private readonly http = inject(HttpClient);

  create(req: CreateReservationRequest): Observable<CreateReservationResponse> {
    return this.http.post<CreateReservationResponse>(`${API}/reservations`, req);
  }

  mine(page = 0, size = 20, status?: ReservationStatus): Observable<Page<Reservation>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<Page<Reservation>>(`${API}/reservations/me`, { params });
  }

  get(id: number): Observable<Reservation> {
    return this.http.get<Reservation>(`${API}/reservations/${id}`);
  }

  cancel(id: number): Observable<Reservation> {
    return this.http.post<Reservation>(`${API}/reservations/${id}/cancel`, {});
  }

  qrCode(id: number): Observable<QrCode> {
    return this.http.get<QrCode>(`${API}/reservations/${id}/qrcode`);
  }

  all(page = 0, size = 20): Observable<Page<Reservation>> {
    return this.http.get<Page<Reservation>>(`${API}/reservations`, { params: { page, size } });
  }
}

/** MS5 payment-service (/api/payments, consultation seulement : l'initiation est faite par MS4). */
@Injectable({ providedIn: 'root' })
export class PaymentApi {
  private readonly http = inject(HttpClient);

  mine(page = 0, size = 20): Observable<Page<Payment>> {
    return this.http.get<Page<Payment>>(`${API}/payments/me`, { params: { page, size, sort: 'createdAt,desc' } });
  }

  get(ref: string): Observable<Payment> {
    return this.http.get<Payment>(`${API}/payments/${ref}`);
  }

  invoice(ref: string): Observable<Invoice> {
    return this.http.get<Invoice>(`${API}/payments/${ref}/invoice`);
  }

  all(page = 0, size = 20): Observable<Page<Payment>> {
    return this.http.get<Page<Payment>>(`${API}/payments`, { params: { page, size, sort: 'createdAt,desc' } });
  }
}
