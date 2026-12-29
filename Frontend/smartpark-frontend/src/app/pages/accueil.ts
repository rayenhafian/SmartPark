import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ReservationApi } from '../core/api';
import { AuthService } from '../core/auth.service';
import { LIBELLE_RESERVATION, dateFr, montant, ton } from '../core/format';
import { Reservation } from '../core/models';
import { ProfileStore } from '../core/profile.store';

@Component({
  selector: 'app-accueil',
  imports: [RouterLink],
  template: `
    <section class="hero">
      <p class="eyebrow">Bienvenue{{ store.profile() ? ', ' + store.profile()!.firstName : '' }}</p>
      <h1>Trouvez, réservez et payez votre place de parking.</h1>
      <div class="actions">
        <a class="btn" routerLink="/parkings">Chercher un parking</a>
        <a class="btn ghost" routerLink="/reservations">Mes réservations</a>
      </div>
    </section>

    @if (store.error()) {
      <p class="alert ko">{{ store.error() }}</p>
    } @else if (!store.hasProfile()) {
      <div class="alert wait">
        <b>Dernière étape avant de réserver :</b> créez votre profil conducteur.
        <a routerLink="/profil">Créer mon profil →</a>
      </div>
    }

    <h2>Prochaines réservations</h2>
    @if (loading()) {
      <p class="muted">Chargement…</p>
    } @else if (next().length === 0) {
      <p class="muted">Aucune réservation à venir.</p>
    } @else {
      <div class="grid">
        @for (r of next(); track r.id) {
          <a class="card link" [routerLink]="['/reservations', r.id]">
            <div class="row">
              <b>Place {{ r.spotNumber }}</b>
              <span class="badge {{ ton(r.status) }}">{{ libelle[r.status] }}</span>
            </div>
            <p class="muted">{{ r.parkingId }}</p>
            <p>{{ dateFr(r.startTime) }} → {{ dateFr(r.endTime) }}</p>
            <p><b>{{ montant(r.amount, r.currency) }}</b></p>
          </a>
        }
      </div>
    }

    <h2>Comment ça marche</h2>
    <div class="grid steps">
      <div class="card"><span class="num">1</span><b>Profil</b><p class="muted">MS1 user-service</p></div>
      <div class="card"><span class="num">2</span><b>Parking</b><p class="muted">MS3 parking-info-service</p></div>
      <div class="card"><span class="num">3</span><b>Réservation</b><p class="muted">MS4 reservation-service</p></div>
      <div class="card"><span class="num">4</span><b>Paiement</b><p class="muted">MS5 payment-service</p></div>
    </div>
  `,
})
export class Accueil implements OnInit {
  protected readonly store = inject(ProfileStore);
  protected readonly auth = inject(AuthService);
  private readonly api = inject(ReservationApi);

  protected readonly next = signal<Reservation[]>([]);
  protected readonly loading = signal(true);
  protected readonly libelle = LIBELLE_RESERVATION;
  protected readonly dateFr = dateFr;
  protected readonly montant = montant;
  protected readonly ton = ton;

  ngOnInit(): void {
    if (!this.store.hasProfile()) {
      this.loading.set(false);
      return;
    }
    this.api.mine(0, 20).subscribe({
      next: (page) => {
        this.next.set(page.content.filter((r) => ['PENDING_PAYMENT', 'CONFIRMED'].includes(r.status)).slice(0, 3));
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
