import { Component, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ParkingApi, ReservationApi } from '../core/api';
import { messageErreur } from '../core/errors';
import { dansHeures, dateFr, maintenantTunis, montant } from '../core/format';
import { CreateReservationResponse, Parking } from '../core/models';
import { ProfileStore } from '../core/profile.store';

/** Page MS4 : choisir la période et réserver. MS4 bloque la place (MS3) et crée le paiement (MS5). */
@Component({
  selector: 'app-reserver',
  imports: [FormsModule, RouterLink],
  template: `
    <a routerLink="/parkings" class="back">← Parkings</a>
    @if (parking(); as p) {
      <h1>{{ p.name }}</h1>
      <p class="muted">{{ p.address }}, {{ p.city }} · {{ p.totalCapacity }} places</p>
      @if (p.simule) { <p class="alert wait">Parking simulé (MS3 pas encore livré).</p> }
    } @else {
      <h1>Réserver</h1>
    }

    @if (!store.hasProfile()) {
      <p class="alert wait">Créez d'abord votre profil conducteur : MS4 vérifie votre profil auprès de MS1 avant toute réservation.
        <a routerLink="/profil">Créer mon profil →</a></p>
    } @else if (created(); as r) {
      <div class="card success">
        <h2>Place {{ r.spotNumber }} bloquée</h2>
        <p>Montant : <b>{{ montant(r.amount, r.currency) }}</b> · à payer avant {{ dateFr(r.expiresAt) }}</p>
        <p class="muted">Référence paiement : {{ r.paymentReference }}</p>
        <div class="actions">
          <button class="btn" (click)="pay(r)">Payer maintenant</button>
          <a class="btn ghost" [routerLink]="['/reservations', r.reservationId]">Voir la réservation</a>
        </div>
      </div>
    } @else {
      <form class="card narrow" (ngSubmit)="reserve()" #f="ngForm">
        <label>Début <input type="datetime-local" name="start" [(ngModel)]="start" required /></label>
        <label>Fin <input type="datetime-local" name="end" [(ngModel)]="end" required /></label>
        <label>Véhicule
          <select name="plate" [(ngModel)]="plate">
            <option value="">— aucun —</option>
            @for (v of store.vehicles(); track v.id) {
              <option [value]="v.plateNumber">{{ v.plateNumber }} · {{ v.brand }} {{ v.model }}</option>
            }
          </select>
        </label>
        @if (available() !== null) { <p class="muted">{{ available() }} place(s) libre(s) sur cette période.</p> }
        @if (error()) { <p class="alert ko">{{ error() }}</p> }
        <button class="btn" [disabled]="f.invalid || busy()">{{ busy() ? 'Réservation…' : 'Réserver' }}</button>
        <p class="muted small">Heures de Tunis. Durée maximale 24 h. La place est bloquée 10 minutes en attendant le paiement.</p>
      </form>
    }
  `,
})
export class Reserver implements OnInit {
  /** Paramètre de l'URL /reserver/:parkingId */
  readonly parkingId = input.required<string>();

  protected readonly store = inject(ProfileStore);
  private readonly parkings = inject(ParkingApi);
  private readonly reservations = inject(ReservationApi);
  private readonly router = inject(Router);

  protected readonly parking = signal<Parking | null>(null);
  protected readonly created = signal<CreateReservationResponse | null>(null);
  protected readonly available = signal<number | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  // Heures de Tunis : début dans 2 h, fin 2 h plus tard
  protected start = dansHeures(2);
  protected end = dansHeures(4);
  protected plate = '';
  protected readonly dateFr = dateFr;
  protected readonly montant = montant;

  ngOnInit(): void {
    this.plate = this.store.vehicles()[0]?.plateNumber ?? '';
    this.parkings.get(this.parkingId()).subscribe({
      next: (p) => this.parking.set(p),
      error: () => this.parking.set(null),
    });
    this.parkings.availability(this.parkingId(), this.sec(this.start), this.sec(this.end))
      .subscribe((n) => this.available.set(n));
  }

  reserve(): void {
    this.error.set('');
    if (this.start <= maintenantTunis()) {
      this.error.set('Le début doit être dans le futur (heure de Tunis : ' + maintenantTunis().replace('T', ' ') + ').');
      return;
    }
    if (this.end <= this.start) {
      this.error.set('La fin doit être après le début.');
      return;
    }
    if (new Date(this.end).getTime() - new Date(this.start).getTime() > 24 * 3600_000) {
      this.error.set('Durée maximale : 24 heures.');
      return;
    }
    this.busy.set(true);
    this.reservations
      .create({ parkingId: this.parkingId(), spotId: null, startTime: this.sec(this.start), endTime: this.sec(this.end), vehiclePlate: this.plate || null })
      .subscribe({
        next: (r) => {
          this.created.set(r);
          this.busy.set(false);
        },
        error: (e) => {
          this.error.set(messageErreur(e));
          this.busy.set(false);
        },
      });
  }

  /** Ouvre la page du fournisseur (sandbox MS5) et suit la réservation jusqu'à la confirmation. */
  pay(r: CreateReservationResponse): void {
    window.open(r.checkoutUrl, '_blank');
    void this.router.navigate(['/reservations', r.reservationId]);
  }

  /** datetime-local donne "2026-12-31T09:00" ; MS4 attend "2026-12-31T09:00:00". */
  private sec(v: string): string {
    return v.length === 16 ? `${v}:00` : v;
  }
}
