import { Component, OnDestroy, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PaymentApi, ReservationApi } from '../core/api';
import { messageErreur } from '../core/errors';
import { LIBELLE_PAIEMENT, LIBELLE_RESERVATION, dateFr, montant, ton } from '../core/format';
import { Invoice, Payment, QrCode, Reservation } from '../core/models';

/**
 * Détail d'une réservation (MS4) avec son paiement (MS5).
 * Tant que le statut est PENDING_PAYMENT, la page interroge MS4 toutes les 2 s :
 * elle passe à CONFIRMED quand MS5 a publié PaymentSucceeded dans RabbitMQ et que MS4 l'a reçu.
 */
@Component({
  selector: 'app-reservation-detail',
  imports: [RouterLink],
  template: `
    <a routerLink="/reservations" class="back">← Mes réservations</a>
    @if (error()) { <p class="alert ko">{{ error() }}</p> }

    @if (r(); as r) {
      <div class="row">
        <h1>Place {{ r.spotNumber }}</h1>
        <span class="badge big {{ ton(r.status) }}">{{ libR[r.status] }}</span>
      </div>
      @if (r.status === 'PENDING_PAYMENT') {
        <p class="alert wait">En attente du paiement… la page se met à jour toute seule.</p>
      }
      @if (r.status === 'CONFIRMED' && justConfirmed()) {
        <p class="alert ok">Paiement reçu : réservation confirmée ✔</p>
      }

      <div class="two">
        <div class="card">
          <h2>Réservation</h2>
          <dl>
            <dt>Parking</dt><dd>{{ r.parkingId }}</dd>
            <dt>Début</dt><dd>{{ dateFr(r.startTime) }}</dd>
            <dt>Fin</dt><dd>{{ dateFr(r.endTime) }}</dd>
            <dt>Véhicule</dt><dd>{{ r.vehiclePlate || '—' }}</dd>
            <dt>Montant</dt><dd><b>{{ montant(r.amount, r.currency) }}</b></dd>
            <dt>Référence</dt><dd><code>{{ r.reservationRef }}</code></dd>
            @if (r.cancelledAt) { <dt>Annulée le</dt><dd>{{ dateFr(r.cancelledAt) }}</dd> }
          </dl>
          <div class="actions">
            @if (r.status === 'PENDING_PAYMENT' && payment()?.checkoutUrl) {
              <a class="btn" [href]="payment()!.checkoutUrl" target="_blank" rel="noopener">Payer</a>
            }
            @if (r.status === 'PENDING_PAYMENT' || r.status === 'CONFIRMED') {
              <button class="btn ghost danger" (click)="cancel(r)" [disabled]="busy()">Annuler</button>
            }
          </div>
        </div>

        <div class="card">
          <h2>Paiement</h2>
          @if (payment(); as p) {
            <dl>
              <dt>Statut</dt><dd><span class="badge {{ ton(p.status) }}">{{ libP[p.status] }}</span></dd>
              <dt>Référence</dt><dd><code>{{ p.paymentRef }}</code></dd>
              @if (p.refundedAmount) { <dt>Remboursé</dt><dd>{{ montant(p.refundedAmount, p.currency) }}</dd> }
              @if (p.failureReason) { <dt>Motif</dt><dd>{{ p.failureReason }}</dd> }
            </dl>
            @if (invoice(); as i) {
              <p class="muted">Facture <b>{{ i.invoiceNumber }}</b> du {{ dateFr(i.issuedAt) }}</p>
            }
          } @else {
            <p class="muted">Aucun paiement.</p>
          }
        </div>
      </div>

      @if (qr(); as q) {
        <div class="card qr">
          <h2>QR code d'accès</h2>
          <img [src]="q.image" alt="QR code de la réservation" width="220" height="220" />
          <p class="muted">Valable jusqu'au {{ dateFr(q.validUntil) }}</p>
        </div>
      }
    } @else if (!error()) {
      <p class="muted">Chargement…</p>
    }
  `,
})
export class ReservationDetail implements OnInit, OnDestroy {
  readonly id = input.required<string>();

  private readonly reservations = inject(ReservationApi);
  private readonly payments = inject(PaymentApi);

  protected readonly r = signal<Reservation | null>(null);
  protected readonly payment = signal<Payment | null>(null);
  protected readonly invoice = signal<Invoice | null>(null);
  protected readonly qr = signal<QrCode | null>(null);
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly justConfirmed = signal(false);

  protected readonly libR = LIBELLE_RESERVATION;
  protected readonly libP = LIBELLE_PAIEMENT;
  protected readonly dateFr = dateFr;
  protected readonly montant = montant;
  protected readonly ton = ton;

  private timer?: ReturnType<typeof setInterval>;

  ngOnInit(): void {
    this.refresh();
  }

  ngOnDestroy(): void {
    clearInterval(this.timer);
  }

  cancel(r: Reservation): void {
    const msg = r.status === 'CONFIRMED' ? 'Annuler cette réservation ? Le paiement sera remboursé.' : 'Annuler cette réservation ?';
    if (!confirm(msg)) return;
    this.busy.set(true);
    this.reservations.cancel(r.id).subscribe({
      next: () => {
        this.busy.set(false);
        // Le remboursement par MS5 prend quelques secondes
        setTimeout(() => this.refresh(), 1500);
        this.refresh();
      },
      error: (e) => {
        this.error.set(messageErreur(e));
        this.busy.set(false);
      },
    });
  }

  private refresh(): void {
    this.reservations.get(Number(this.id())).subscribe({
      next: (res) => {
        const before = this.r()?.status;
        this.r.set(res);
        if (before === 'PENDING_PAYMENT' && res.status === 'CONFIRMED') this.justConfirmed.set(true);
        this.loadPayment(res);
        this.qr.set(null);
        if (res.status === 'CONFIRMED') {
          this.reservations.qrCode(res.id).subscribe({ next: (q) => this.qr.set(q), error: () => this.qr.set(null) });
        }
        this.poll(res.status === 'PENDING_PAYMENT');
      },
      error: (e) => {
        this.error.set(messageErreur(e));
        this.poll(false);
      },
    });
  }

  private loadPayment(res: Reservation): void {
    if (!res.paymentReference) return;
    this.payments.get(res.paymentReference).subscribe({
      next: (p) => {
        this.payment.set(p);
        if (p.status !== 'PENDING' && p.status !== 'FAILED') {
          this.payments.invoice(p.paymentRef).subscribe({ next: (i) => this.invoice.set(i), error: () => this.invoice.set(null) });
        }
      },
      error: () => this.payment.set(null),
    });
  }

  private poll(on: boolean): void {
    if (on && !this.timer) {
      this.timer = setInterval(() => this.refresh(), 2000);
    } else if (!on && this.timer) {
      clearInterval(this.timer);
      this.timer = undefined;
    }
  }
}
