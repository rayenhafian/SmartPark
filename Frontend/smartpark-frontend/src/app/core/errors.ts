import { HttpErrorResponse } from '@angular/common/http';

/** Message lisible à partir du format d'erreur commun des microservices ({ status, message }). */
export function messageErreur(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) {
      return 'Service injoignable : la Gateway (8085) est-elle lancée ?';
    }
    const body = err.error as { message?: string } | null;
    const detail = body && typeof body === 'object' && body.message ? body.message : err.statusText;
    switch (err.status) {
      case 401:
        return 'Session expirée : reconnectez-vous.';
      case 403:
        return `Accès refusé (403) : ${detail}`;
      case 404:
        return `Introuvable (404) : ${detail}`;
      case 503:
        return `Service momentanément indisponible (503) : ${detail}`;
      default:
        return `Erreur ${err.status} : ${detail}`;
    }
  }
  return 'Erreur inattendue.';
}
