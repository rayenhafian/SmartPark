import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ParkingApi } from '../core/api';
import { messageErreur } from '../core/errors';
import { montant } from '../core/format';
import { Parking } from '../core/models';

/** Page MS3 : recherche de parkings par ville. */
@Component({
  selector: 'app-parkings',
  imports: [FormsModule, RouterLink],
  template: `
    <h1>Parkings</h1>
    <form class="search" (ngSubmit)="search()">
      <input name="city" [(ngModel)]="city" placeholder="Ville (ex. Tunis)" />
      <button class="btn">Rechercher</button>
    </form>

    @if (simule()) {
      <p class="alert wait">MS3 (parking-info-service) ne répond pas encore : parkings <b>simulés</b> pour la démonstration.</p>
    }
    @if (error()) { <p class="alert ko">{{ error() }}</p> }

    @if (loading()) {
      <p class="muted">Recherche…</p>
    } @else {
      <div class="grid">
        @for (p of parkings(); track p.id) {
          <div class="card">
            <div class="row"><b>{{ p.name }}</b><span class="badge neutral">{{ p.city }}</span></div>
            <p class="muted">{{ p.address }}</p>
            <p>{{ p.totalCapacity }} places · {{ tarif(p) }}</p>
            <a class="btn" [routerLink]="['/reserver', p.id]">Réserver</a>
          </div>
        } @empty {
          <p class="muted">Aucun parking trouvé.</p>
        }
      </div>
    }
  `,
})
export class Parkings implements OnInit {
  private readonly api = inject(ParkingApi);
  protected city = '';
  protected readonly parkings = signal<Parking[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal('');
  protected readonly simule = signal(false);

  ngOnInit(): void {
    this.search();
  }

  search(): void {
    this.loading.set(true);
    this.error.set('');
    this.api.search(this.city).subscribe({
      next: (list) => {
        this.parkings.set(list);
        this.simule.set(list.some((p) => p.simule));
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(messageErreur(e));
        this.loading.set(false);
      },
    });
  }

  tarif(p: Parking): string {
    const t = p.tariffs?.[0];
    return t ? `${montant(t.pricePerHour, t.currency)} / heure` : 'tarif non renseigné';
  }
}
