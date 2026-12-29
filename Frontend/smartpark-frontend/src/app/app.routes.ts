import { Routes } from '@angular/router';
import { adminGuard } from './core/admin.guard';

export const routes: Routes = [
  { path: '', loadComponent: () => import('./pages/accueil').then((m) => m.Accueil), title: 'SmartPark' },
  { path: 'profil', loadComponent: () => import('./pages/profil').then((m) => m.Profil), title: 'Mon profil · SmartPark' },
  { path: 'parkings', loadComponent: () => import('./pages/parkings').then((m) => m.Parkings), title: 'Parkings · SmartPark' },
  { path: 'reserver/:parkingId', loadComponent: () => import('./pages/reserver').then((m) => m.Reserver), title: 'Réserver · SmartPark' },
  { path: 'reservations', loadComponent: () => import('./pages/reservations').then((m) => m.Reservations), title: 'Mes réservations · SmartPark' },
  { path: 'reservations/:id', loadComponent: () => import('./pages/reservation-detail').then((m) => m.ReservationDetail), title: 'Réservation · SmartPark' },
  { path: 'paiements', loadComponent: () => import('./pages/paiements').then((m) => m.Paiements), title: 'Mes paiements · SmartPark' },
  { path: 'admin', canActivate: [adminGuard], loadComponent: () => import('./pages/admin').then((m) => m.Admin), title: 'Administration · SmartPark' },
  { path: '**', redirectTo: '' },
];
