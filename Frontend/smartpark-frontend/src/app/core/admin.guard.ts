import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Page réservée au rôle ADMIN du realm. */
export const adminGuard: CanActivateFn = () =>
  inject(AuthService).hasRole('ADMIN') ? true : inject(Router).createUrlTree(['/']);
