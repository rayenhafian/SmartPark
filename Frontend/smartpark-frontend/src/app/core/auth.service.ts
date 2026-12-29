import { Injectable, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { environment } from '../../environments/environment';

/**
 * Connexion Keycloak (chapitre 8) : redirection vers la page de connexion du realm "smartpark",
 * flux "authorization code" + PKCE, puis le token est ajouté à chaque appel à la Gateway.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = new Keycloak({
    url: environment.keycloak.url,
    realm: environment.keycloak.realm,
    clientId: environment.keycloak.clientId,
  });

  /** Nom affiché dans le menu. */
  readonly username = signal('');
  readonly roles = signal<string[]>([]);

  async init(): Promise<void> {
    await this.keycloak.init({
      onLoad: 'login-required',
      pkceMethod: 'S256',
      checkLoginIframe: false,
    });
    this.refreshProfile();
    // Renouvelle le token avant son expiration
    this.keycloak.onTokenExpired = () => void this.keycloak.updateToken(30).then(() => this.refreshProfile());
  }

  /** Token valide au moins 30 secondes (renouvelé si besoin). */
  async token(): Promise<string | undefined> {
    try {
      await this.keycloak.updateToken(30);
    } catch {
      await this.keycloak.login();
    }
    return this.keycloak.token;
  }

  /** "sub" du token = keycloakId utilisé par MS1, MS4 et MS5. */
  get keycloakId(): string {
    return this.keycloak.tokenParsed?.sub ?? '';
  }

  get email(): string {
    return (this.keycloak.tokenParsed?.['email'] as string) ?? '';
  }

  get firstName(): string {
    return (this.keycloak.tokenParsed?.['given_name'] as string) ?? '';
  }

  get lastName(): string {
    return (this.keycloak.tokenParsed?.['family_name'] as string) ?? '';
  }

  hasRole(role: string): boolean {
    return this.roles().includes(role);
  }

  logout(): void {
    void this.keycloak.logout({ redirectUri: window.location.origin });
  }

  private refreshProfile(): void {
    const t = this.keycloak.tokenParsed;
    this.username.set((t?.['preferred_username'] as string) ?? '');
    this.roles.set(t?.realm_access?.roles ?? []);
  }
}
