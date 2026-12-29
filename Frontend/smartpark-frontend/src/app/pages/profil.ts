import { Component, inject, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { Observable } from 'rxjs';
import { UserApi } from '../core/api';
import { AuthService } from '../core/auth.service';
import { messageErreur } from '../core/errors';
import { UserProfileRequest, VehicleRequest } from '../core/models';
import { ProfileStore } from '../core/profile.store';

/** Page MS1 : création ou modification du profil, gestion des véhicules. */
@Component({
  selector: 'app-profil',
  imports: [FormsModule],
  template: `
    <h1>Mon profil</h1>
    <p class="muted">Compte Keycloak : <b>{{ auth.username() }}</b> · identifiant <code>{{ auth.keycloakId }}</code></p>

    @if (message()) { <p class="alert ok">{{ message() }}</p> }
    @if (error()) { <p class="alert ko">{{ error() }}</p> }

    <div class="two">
      <form class="card" (ngSubmit)="saveProfile()" #f="ngForm">
        <h2>{{ store.hasProfile() ? 'Mes informations' : 'Créer mon profil conducteur' }}</h2>
        <label>Prénom <input name="firstName" [(ngModel)]="form.firstName" required maxlength="50" /></label>
        <label>Nom <input name="lastName" [(ngModel)]="form.lastName" required maxlength="50" /></label>
        <label>Email <input name="email" type="email" [(ngModel)]="form.email" required email /></label>
        <label>Téléphone <input name="phone" [(ngModel)]="form.phone" placeholder="+21620123456" pattern="^\\+?[0-9]{6,15}$" /></label>
        <label>Préférences <input name="preferences" [(ngModel)]="form.preferences" placeholder="ex. place PMR, couvert…" /></label>
        <button class="btn" [disabled]="f.invalid || busy()">{{ store.hasProfile() ? 'Enregistrer' : 'Créer mon profil' }}</button>
      </form>

      <div class="card">
        <h2>Mes véhicules</h2>
        @if (!store.hasProfile()) {
          <p class="muted">Créez d'abord votre profil.</p>
        } @else {
          @for (v of store.vehicles(); track v.id) {
            <div class="row line">
              <span><b>{{ v.plateNumber }}</b> · {{ v.brand }} {{ v.model }} {{ v.color ? '· ' + v.color : '' }}</span>
              <button class="btn ghost small" (click)="removeVehicle(v.id)">Supprimer</button>
            </div>
          } @empty {
            <p class="muted">Aucun véhicule.</p>
          }
          <form (ngSubmit)="addVehicle(vf)" #vf="ngForm" class="inline">
            <input name="plateNumber" [(ngModel)]="vehicle.plateNumber" placeholder="Immatriculation" required maxlength="20" />
            <input name="brand" [(ngModel)]="vehicle.brand" placeholder="Marque" required maxlength="50" />
            <input name="model" [(ngModel)]="vehicle.model" placeholder="Modèle" required maxlength="50" />
            <input name="color" [(ngModel)]="vehicle.color" placeholder="Couleur" maxlength="30" />
            <button class="btn" [disabled]="vf.invalid || busy()">Ajouter</button>
          </form>
        }
      </div>
    </div>
  `,
})
export class Profil {
  protected readonly store = inject(ProfileStore);
  protected readonly auth = inject(AuthService);
  private readonly api = inject(UserApi);

  protected readonly busy = signal(false);
  protected readonly message = signal('');
  protected readonly error = signal('');

  protected form: UserProfileRequest = this.initForm();
  protected vehicle: VehicleRequest = { plateNumber: '', brand: '', model: '', color: '' };

  private initForm(): UserProfileRequest {
    const p = this.store.profile();
    return p
      ? { firstName: p.firstName, lastName: p.lastName, email: p.email, phone: p.phone, preferences: p.preferences }
      : { firstName: this.auth.firstName, lastName: this.auth.lastName, email: this.auth.email, phone: '', preferences: '' };
  }

  saveProfile(): void {
    const body: UserProfileRequest = { ...this.form, phone: this.form.phone || null, preferences: this.form.preferences || null };
    const p = this.store.profile();
    this.run(p ? this.api.update(p.id, body) : this.api.create(body), p ? 'Profil enregistré.' : 'Profil créé : vous pouvez réserver.');
  }

  addVehicle(vf: NgForm): void {
    const p = this.store.profile();
    if (!p) return;
    this.run(this.api.addVehicle(p.id, { ...this.vehicle, color: this.vehicle.color || null }), 'Véhicule ajouté.', () => {
      vf.resetForm();
      this.vehicle = { plateNumber: '', brand: '', model: '', color: '' };
    });
  }

  removeVehicle(id: number): void {
    this.run(this.api.deleteVehicle(id), 'Véhicule supprimé.');
  }

  private run(call: Observable<unknown>, ok: string, after?: () => void): void {
    this.busy.set(true);
    this.message.set('');
    this.error.set('');
    call.subscribe({
      next: async () => {
        await this.store.load();
        this.form = this.initForm();
        after?.();
        this.message.set(ok);
        this.busy.set(false);
      },
      error: (e) => {
        this.error.set(messageErreur(e));
        this.busy.set(false);
      },
    });
  }
}
