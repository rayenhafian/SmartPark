import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ReservationApi } from '../core/api';
import { messageErreur } from '../core/errors';
import { LIBELLE_RESERVATION, dateFr, montant, ton } from '../core/format';
import { Reservation, ReservationStatus } from '../core/models';
import { ProfileStore } from '../core/profile.store';

/** Page MS4 : historique des réservations du conducteur (GET /api/reservations/me). */
@Component({
  selector: 'app-reservations',
  imports: [RouterLink, FormsModule],
  template: `
    <div class="row">
      <h1>Mes réservations</h1>
      <select [(ngModel)]="status" (ngModelChange)="load(0)" name="status">
        <option [ngValue]="undefined">Tous les statuts</option>
        @for (s of statuses; track s) { <option [ngValue]="s">{{ libelle[s] }}</option> }
      </select>
    </div>
    @if (!store.hasProfile()) {
      <p class="alert wait">Créez votre profil pour réserver. <a routerLink="/profil">Mon profil →</a></p>
    }
    @if (error()) { <p class="alert ko">{{ error() }}</p> }

    <table class="table">
      <thead><tr><th>Place</th><th>Parking</th><th>Début</th><th>Fin</th><th>Montant</th><th>Statut</th><th></th></tr></thead>
      <tbody>
        @for (r of list(); track r.id) {
          <tr>
            <td><b>{{ r.spotNumber }}</b></td>
            <td>{{ r.parkingId }}</td>
            <td>{{ dateFr(r.startTime) }}</td>
            <td>{{ dateFr(r.endTime) }}</td>
            <td>{{ montant(r.amount, r.currency) }}</td>
            <td><span class="badge {{ ton(r.status) }}">{{ libelle[r.status] }}</span></td>
            <td><a [routerLink]="['/reservations', r.id]">Détail →</a></td>
          </tr>
        } @empty {
          <tr><td colspan="7" class="muted">{{ loading() ? 'Chargement…' : 'Aucune réservation.' }}</td></tr>
        }
      </tbody>
    </table>
    <div class="pager">
      <button class="btn ghost small" [disabled]="page() === 0" (click)="load(page() - 1)">← Précédent</button>
      <span>Page {{ page() + 1 }} / {{ pages() || 1 }}</span>
      <button class="btn ghost small" [disabled]="page() + 1 >= pages()" (click)="load(page() + 1)">Suivant →</button>
    </div>
  `,
})
export class Reservations implements OnInit {
  protected readonly store = inject(ProfileStore);
  private readonly api = inject(ReservationApi);

  protected readonly list = signal<Reservation[]>([]);
  protected readonly page = signal(0);
  protected readonly pages = signal(0);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected status: ReservationStatus | undefined;

  protected readonly statuses = Object.keys(LIBELLE_RESERVATION) as ReservationStatus[];
  protected readonly libelle = LIBELLE_RESERVATION;
  protected readonly dateFr = dateFr;
  protected readonly montant = montant;
  protected readonly ton = ton;

  ngOnInit(): void {
    this.load(0);
  }

  load(page: number): void {
    this.loading.set(true);
    this.error.set('');
    this.api.mine(page, 10, this.status).subscribe({
      next: (p) => {
        this.list.set(p.content);
        this.page.set(p.number);
        this.pages.set(p.totalPages);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(messageErreur(e));
        this.loading.set(false);
      },
    });
  }
}
