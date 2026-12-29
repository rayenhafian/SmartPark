import { Component, OnInit, inject, signal } from '@angular/core';
import { PaymentApi, ReservationApi, UserApi } from '../core/api';
import { messageErreur } from '../core/errors';
import { LIBELLE_PAIEMENT, LIBELLE_RESERVATION, dateFr, montant, ton } from '../core/format';
import { Payment, Reservation, UserProfile } from '../core/models';

type Onglet = 'users' | 'reservations' | 'payments';

/** Administration (rôle ADMIN) : listes complètes de MS1, MS4 et MS5. */
@Component({
  selector: 'app-admin',
  template: `
    <h1>Administration</h1>
    <div class="tabs">
      <button [class.on]="tab() === 'users'" (click)="open('users')">Conducteurs (MS1)</button>
      <button [class.on]="tab() === 'reservations'" (click)="open('reservations')">Réservations (MS4)</button>
      <button [class.on]="tab() === 'payments'" (click)="open('payments')">Paiements (MS5)</button>
    </div>
    @if (error()) { <p class="alert ko">{{ error() }}</p> }

    @switch (tab()) {
      @case ('users') {
        <table class="table">
          <thead><tr><th>#</th><th>Nom</th><th>Email</th><th>Téléphone</th><th>Statut</th><th></th></tr></thead>
          <tbody>
            @for (u of users(); track u.id) {
              <tr>
                <td>{{ u.id }}</td><td>{{ u.firstName }} {{ u.lastName }}</td><td>{{ u.email }}</td><td>{{ u.phone || '—' }}</td>
                <td><span class="badge {{ u.active ? 'ok' : 'ko' }}">{{ u.active ? 'Actif' : 'Désactivé' }}</span></td>
                <td><button class="btn ghost small" (click)="toggle(u)">{{ u.active ? 'Désactiver' : 'Activer' }}</button></td>
              </tr>
            } @empty { <tr><td colspan="6" class="muted">Aucun conducteur.</td></tr> }
          </tbody>
        </table>
      }
      @case ('reservations') {
        <table class="table">
          <thead><tr><th>#</th><th>Conducteur</th><th>Parking</th><th>Place</th><th>Début</th><th>Montant</th><th>Statut</th></tr></thead>
          <tbody>
            @for (r of reservations(); track r.id) {
              <tr>
                <td>{{ r.id }}</td><td><code>{{ r.driverKeycloakId.slice(0, 8) }}…</code></td><td>{{ r.parkingId }}</td><td>{{ r.spotNumber }}</td>
                <td>{{ dateFr(r.startTime) }}</td><td>{{ montant(r.amount, r.currency) }}</td>
                <td><span class="badge {{ ton(r.status) }}">{{ libR[r.status] }}</span></td>
              </tr>
            } @empty { <tr><td colspan="7" class="muted">Aucune réservation.</td></tr> }
          </tbody>
        </table>
      }
      @case ('payments') {
        <table class="table">
          <thead><tr><th>Date</th><th>Référence</th><th>Montant</th><th>Remboursé</th><th>Statut</th></tr></thead>
          <tbody>
            @for (p of payments(); track p.paymentRef) {
              <tr>
                <td>{{ dateFr(p.createdAt) }}</td><td><code>{{ p.paymentRef }}</code></td><td>{{ montant(p.amount, p.currency) }}</td>
                <td>{{ p.refundedAmount ? montant(p.refundedAmount, p.currency) : '—' }}</td>
                <td><span class="badge {{ ton(p.status) }}">{{ libP[p.status] }}</span></td>
              </tr>
            } @empty { <tr><td colspan="5" class="muted">Aucun paiement.</td></tr> }
          </tbody>
        </table>
      }
    }
  `,
})
export class Admin implements OnInit {
  private readonly userApi = inject(UserApi);
  private readonly reservationApi = inject(ReservationApi);
  private readonly paymentApi = inject(PaymentApi);

  protected readonly tab = signal<Onglet>('users');
  protected readonly users = signal<UserProfile[]>([]);
  protected readonly reservations = signal<Reservation[]>([]);
  protected readonly payments = signal<Payment[]>([]);
  protected readonly error = signal('');
  protected readonly libR = LIBELLE_RESERVATION;
  protected readonly libP = LIBELLE_PAIEMENT;
  protected readonly dateFr = dateFr;
  protected readonly montant = montant;
  protected readonly ton = ton;

  ngOnInit(): void {
    this.open('users');
  }

  open(tab: Onglet): void {
    this.tab.set(tab);
    this.error.set('');
    const fail = (e: unknown) => this.error.set(messageErreur(e));
    if (tab === 'users') this.userApi.all().subscribe({ next: (p) => this.users.set(p.content), error: fail });
    if (tab === 'reservations') this.reservationApi.all().subscribe({ next: (p) => this.reservations.set(p.content), error: fail });
    if (tab === 'payments') this.paymentApi.all().subscribe({ next: (p) => this.payments.set(p.content), error: fail });
  }

  toggle(u: UserProfile): void {
    this.userApi.setActive(u.id, !u.active).subscribe({
      next: () => this.open('users'),
      error: (e) => this.error.set(messageErreur(e)),
    });
  }
}
