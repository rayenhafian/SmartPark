/** Formats des réponses des microservices (copiés de leurs DTO Java). */

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

// ---------- MS1 user-service ----------
export interface UserProfile {
  id: number;
  keycloakId: string;
  firstName: string;
  lastName: string;
  email: string;
  phone: string | null;
  preferences: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface UserProfileRequest {
  firstName: string;
  lastName: string;
  email: string;
  phone: string | null;
  preferences: string | null;
}

export interface Vehicle {
  id: number;
  plateNumber: string;
  brand: string;
  model: string;
  color: string | null;
  userProfileId: number;
}

export interface VehicleRequest {
  plateNumber: string;
  brand: string;
  model: string;
  color: string | null;
}

// ---------- MS3 parking-info-service (doc section 5.3) ----------
export interface Tariff {
  label: string;
  pricePerHour: number;
  dailyMaxPrice?: number | null;
  currency: string;
}

export interface Parking {
  id: string;
  name: string;
  address: string;
  city: string;
  totalCapacity: number;
  tariffs?: Tariff[];
  active?: boolean;
  attributes?: Record<string, unknown>;
  /** true si la donnée vient du mode simulé (MS3 absent). */
  simule?: boolean;
}

export interface Availability {
  parkingId?: string;
  availableSpots?: number;
  available?: number;
  updatedAt?: string;
}

// ---------- MS4 reservation-service ----------
export type ReservationStatus =
  | 'PENDING_PAYMENT'
  | 'CONFIRMED'
  | 'PAYMENT_FAILED'
  | 'EXPIRED'
  | 'CANCELLED'
  | 'COMPLETED';

export interface CreateReservationRequest {
  parkingId: string;
  spotId: string | null;
  startTime: string;
  endTime: string;
  vehiclePlate: string | null;
}

export interface CreateReservationResponse {
  reservationId: number;
  reservationRef: string;
  status: ReservationStatus;
  spotNumber: string;
  amount: number;
  currency: string;
  expiresAt: string;
  paymentReference: string;
  checkoutUrl: string;
}

export interface Reservation {
  id: number;
  reservationRef: string;
  driverKeycloakId: string;
  parkingId: string;
  spotId: string;
  spotNumber: string;
  vehiclePlate: string | null;
  startTime: string;
  endTime: string;
  amount: number;
  currency: string;
  status: ReservationStatus;
  expiresAt: string | null;
  paymentReference: string | null;
  cancelledAt: string | null;
  cancellationReason: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface QrCode {
  reservationRef: string;
  code: string;
  generatedAt: string;
  validUntil: string;
  /** data:image/png;base64,... */
  image: string;
}

// ---------- MS5 payment-service ----------
export type PaymentStatus = 'PENDING' | 'SUCCEEDED' | 'FAILED' | 'PARTIALLY_REFUNDED' | 'REFUNDED';

export interface Payment {
  paymentRef: string;
  reservationRef: string;
  driverKeycloakId: string;
  amount: number;
  currency: string;
  status: PaymentStatus;
  failureReason: string | null;
  refundedAmount: number | null;
  providerReference: string | null;
  checkoutUrl: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface Invoice {
  invoiceNumber: string;
  paymentRef: string;
  reservationRef: string;
  amount: number;
  currency: string;
  issuedAt: string;
}
