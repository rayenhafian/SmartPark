import { ReservationStatus, PaymentStatus } from './models';

/** "2026-12-31T09:00:00" -> "31/12/2026 09:00" (heures de Tunis, renvoyées telles quelles par MS4). */
export function dateFr(value: string | null | undefined): string {
  if (!value) {
    return '—';
  }
  const [d, t = ''] = value.split('T');
  const [y, m, j] = d.split('-');
  return `${j}/${m}/${y} ${t.slice(0, 5)}`.trim();
}

export function montant(value: number | null | undefined, currency = 'TND'): string {
  return value == null ? '—' : `${Number(value).toFixed(3)} ${currency}`;
}

export const LIBELLE_RESERVATION: Record<ReservationStatus, string> = {
  PENDING_PAYMENT: 'En attente de paiement',
  CONFIRMED: 'Confirmée',
  PAYMENT_FAILED: 'Paiement refusé',
  EXPIRED: 'Expirée',
  CANCELLED: 'Annulée',
  COMPLETED: 'Terminée',
};

export const LIBELLE_PAIEMENT: Record<PaymentStatus, string> = {
  PENDING: 'En attente',
  SUCCEEDED: 'Payé',
  FAILED: 'Échoué',
  PARTIALLY_REFUNDED: 'Remboursé en partie',
  REFUNDED: 'Remboursé',
};

/** Classe CSS du badge selon le statut. */
export function ton(status: string): string {
  if (['CONFIRMED', 'SUCCEEDED', 'COMPLETED'].includes(status)) return 'ok';
  if (['PENDING_PAYMENT', 'PENDING'].includes(status)) return 'wait';
  if (['REFUNDED', 'PARTIALLY_REFUNDED', 'CANCELLED', 'EXPIRED'].includes(status)) return 'neutral';
  return 'ko';
}

/**
 * Valeur pour <input type="datetime-local"> : maintenant + n heures, arrondi à l'heure,
 * en heure de TUNIS (MS4 travaille en Africa/Tunis), quel que soit le fuseau du PC.
 */
export function dansHeures(n: number): string {
  const d = new Date(Date.now() + n * 3600_000);
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Africa/Tunis', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', hourCycle: 'h23',
  }).formatToParts(d);
  const v = (t: string) => parts.find((p) => p.type === t)?.value ?? '00';
  return `${v('year')}-${v('month')}-${v('day')}T${v('hour')}:00`;
}

/** Heure actuelle à Tunis, même format que datetime-local (pour comparer). */
export function maintenantTunis(): string {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Africa/Tunis', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(new Date());
  const v = (t: string) => parts.find((p) => p.type === t)?.value ?? '00';
  return `${v('year')}-${v('month')}-${v('day')}T${v('hour')}:${v('minute')}`;
}
