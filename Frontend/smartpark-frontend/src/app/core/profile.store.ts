import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { UserApi } from './api';
import { AuthService } from './auth.service';
import { messageErreur } from './errors';
import { UserProfile, Vehicle } from './models';

/** Profil MS1 du conducteur connecté, partagé par toutes les pages. */
@Injectable({ providedIn: 'root' })
export class ProfileStore {
  private readonly api = inject(UserApi);
  private readonly auth = inject(AuthService);

  readonly profile = signal<UserProfile | null>(null);
  readonly vehicles = signal<Vehicle[]>([]);
  readonly loaded = signal(false);
  readonly error = signal('');
  /** Sans profil MS1, MS4 refuse toute réservation (403) : le site le demande d'abord. */
  readonly hasProfile = computed(() => this.profile() !== null);

  async load(): Promise<void> {
    this.error.set('');
    try {
      const p = await firstValueFrom(this.api.myProfile(this.auth.keycloakId));
      this.profile.set(p);
      this.vehicles.set(p ? await firstValueFrom(this.api.vehicles(p.id)) : []);
    } catch (e) {
      this.error.set(messageErreur(e));
    } finally {
      this.loaded.set(true);
    }
  }
}
