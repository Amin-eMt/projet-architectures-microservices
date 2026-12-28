import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { KeyValuePipe } from '@angular/common';
import { auth } from './main';

type Credit = { reference: string; amount: number; months: number; status: string; channel: string; reason?: string; submittedAt: string };
type Statement = { month: string; accountId: string; openingBalance: number; closingBalance: number; totalDebits: number; totalCredits: number };
type Totals = { count: number; debits: number; credits: number };
type Account = { id: string; type: string; balance: number };
type Operation = { id: string; occurredAt: string; type: string; amount: number; balanceAfter: number };

@Component({
  selector: 'app-root', standalone: true, imports: [FormsModule, KeyValuePipe],
  templateUrl: './app.component.html'
})
export class AppComponent implements OnInit {
  readonly credits = signal<Credit[]>([]);
  readonly stats = signal<{ pending: number; accepted: number; refused: number; averageDecisionHours: number } | null>(null);
  readonly analytics = signal<Record<string, Totals>>({});
  readonly statements = signal<Statement[]>([]);
  readonly accounts = signal<Account[]>([]);
  readonly selectedStatement = signal<Statement | null>(null);
  readonly statementOperations = signal<Operation[]>([]);
  readonly message = signal('');
  readonly code = signal('');
  amount = 10000; months = 24; accountId = ''; from = ''; to = ''; decisionReason = ''; jobMonth = new Date().toISOString().slice(0, 7);
  readonly adviser = auth.hasRealmRole('CONSEILLER');
  readonly client = auth.hasRealmRole('CLIENT');
  readonly username = auth.tokenParsed?.['preferred_username'] || 'Utilisateur';

  async ngOnInit() { await this.refresh(); setInterval(() => void this.refresh(), 5000); }
  async api<T>(service: string, path: string, init: RequestInit = {}): Promise<T> {
    await auth.updateToken(30);
    const response = await fetch(`http://localhost:18099/${service}${path}`, {
      ...init, headers: { 'Authorization': `Bearer ${auth.token}`, 'Content-Type': 'application/json', ...(init.headers || {}) }
    });
    if (!response.ok) throw new Error(`${response.status} ${await response.text()}`);
    return response.headers.get('content-type')?.includes('application/json') ? response.json() : response.text() as T;
  }
  async run(action: () => Promise<void>) {
    try { await action(); await this.refresh(); }
    catch (error) { this.message.set(String(error)); }
  }
  async refresh() {
    try {
      if (this.client) {
        this.credits.set(await this.api<Credit[]>('credit-service', '/credits/mine'));
        const accounts = await this.api<Account[]>('ebank-service', '/accounts/mine');
        this.accounts.set(accounts);
        if (!accounts.some(account => account.id === this.accountId)) this.accountId = accounts[0]?.id || '';
      }
      if (this.adviser) {
        this.credits.set(await this.api<Credit[]>('credit-service', '/credits'));
        const query = new URLSearchParams();
        if (this.from) query.set('from', new Date(this.from).toISOString());
        if (this.to) query.set('to', new Date(this.to + 'T23:59:59Z').toISOString());
        this.stats.set(await this.api('credit-service', '/credits/stats?' + query));
        this.analytics.set(await this.api('analytics-service', '/analytics/accounts'));
      }
      if (this.accountId) this.statements.set(await this.api('ebank-service', `/accounts/${encodeURIComponent(this.accountId)}/statements`));
      else this.statements.set([]);
    } catch (error) { this.message.set(String(error)); }
  }
  submit() { void this.run(async () => {
    const confirmed = window.confirm(`Confirmer une demande de ${this.amount} sur ${this.months} mois ?`);
    if (!confirmed) return;
    const credit = await this.api<Credit>('credit-service', '/credits', { method: 'POST', body: JSON.stringify({ amount: this.amount, months: this.months }) });
    this.message.set(`Référence : ${credit.reference}`);
  }); }
  link() { void this.run(async () => {
    const result = await this.api<{ code: string }>('credit-service', '/credits/telegram/link-code', { method: 'POST' });
    this.code.set(result.code);
  }); }
  decide(reference: string, status: 'ACCEPTED' | 'REFUSED') { void this.run(async () => {
    await this.api('credit-service', `/credits/${reference}/decision`, { method: 'PATCH', body: JSON.stringify({ status, reason: this.decisionReason }) });
  }); }
  generate() { void this.run(async () => { await this.api('ebank-service', `/statements/jobs/${this.jobMonth}`, { method: 'POST' }); }); }
  view(statement: Statement) { void this.run(async () => {
    this.statementOperations.set(await this.api<Operation[]>('ebank-service',
      `/accounts/${encodeURIComponent(statement.accountId)}/statements/${statement.month}/operations`));
    this.selectedStatement.set(statement);
  }); }
  changeAccount() { this.selectedStatement.set(null); this.statementOperations.set([]); void this.refresh(); }
  async download(statement: Statement) {
    try {
      const csv = await this.api<string>('ebank-service', `/accounts/${encodeURIComponent(statement.accountId)}/statements/${statement.month}`);
      const link = document.createElement('a'); link.href = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
      link.download = `releve-${statement.accountId}-${statement.month}.csv`; link.click(); URL.revokeObjectURL(link.href);
    } catch (error) { this.message.set(String(error)); }
  }
  logout() { void auth.logout(); }
}
