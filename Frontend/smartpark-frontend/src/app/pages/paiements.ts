import { Component, OnInit, inject, signal } from '@angular/core';
import { PaymentApi } from '../core/api';
import { messageErreur } from '../core/errors';
import { LIBELLE_PAIEMENT, dateFr, montant, ton } from '../core/format';
import { Invoice, Payment } from '../core/models';

/** Page MS5 : paiements et factures du conducteur (GET /api/payments/me). */
@Component({
  selector: 'app-paiements',
  template: `
    <h1>Mes paiements</h1>
    @if (error()) { <p class="alert ko">{{ error() }}</p> }

    <table class="table">
      <thead><tr><th>Date</th><th>Référence</th><th>Montant</th><th>Remboursé</th><th>Statut</th><th></th></tr></thead>
      <tbody>
        @for (p of list(); track p.paymentRef) {
          <tr>
            <td>{{ dateFr(p.createdAt) }}</td>
            <td><code>{{ p.paymentRef }}</code></td>
            <td>{{ montant(p.amount, p.currency) }}</td>
            <td>{{ p.refundedAmount ? montant(p.refundedAmount, p.currency) : '—' }}</td>
            <td><span class="badge {{ ton(p.status) }}">{{ libelle[p.status] }}</span></td>
            <td>
              @if (p.status !== 'PENDING' && p.status !== 'FAILED') {
                <button class="btn ghost small" (click)="showInvoice(p)">Facture</button>
              }
            </td>
          </tr>
        } @empty {
          <tr><td colspan="6" class="muted">{{ loading() ? 'Chargement…' : 'Aucun paiement.' }}</td></tr>
        }
      </tbody>
    </table>

    @if (invoice(); as i) {
      <div class="card invoice">
        <div class="row"><h2>Facture {{ i.invoiceNumber }}</h2><button class="btn ghost small" (click)="invoice.set(null)">Fermer</button></div>
        <dl>
          <dt>Émise le</dt><dd>{{ dateFr(i.issuedAt) }}</dd>
          <dt>Paiement</dt><dd><code>{{ i.paymentRef }}</code></dd>
          <dt>Réservation</dt><dd><code>{{ i.reservationRef }}</code></dd>
          <dt>Montant</dt><dd><b>{{ montant(i.amount, i.currency) }}</b></dd>
        </dl>
        <button class="btn small" (click)="print()">Imprimer</button>
      </div>
    }
  `,
})
export class Paiements implements OnInit {
  private readonly api = inject(PaymentApi);
  protected readonly list = signal<Payment[]>([]);
  protected readonly invoice = signal<Invoice | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly libelle = LIBELLE_PAIEMENT;
  protected readonly dateFr = dateFr;
  protected readonly montant = montant;
  protected readonly ton = ton;

  ngOnInit(): void {
    this.api.mine(0, 50).subscribe({
      next: (p) => {
        this.list.set(p.content);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(messageErreur(e));
        this.loading.set(false);
      },
    });
  }

  showInvoice(p: Payment): void {
    this.api.invoice(p.paymentRef).subscribe({
      next: (i) => this.invoice.set(i),
      error: (e) => this.error.set(messageErreur(e)),
    });
  }

  print(): void {
    window.print();
  }
}
