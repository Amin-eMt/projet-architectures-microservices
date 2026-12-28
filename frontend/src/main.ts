import { bootstrapApplication } from '@angular/platform-browser';
import Keycloak from 'keycloak-js';
import { AppComponent } from './app.component';

export const auth = new Keycloak({ url: 'http://localhost:8088', realm: 'ebank', clientId: 'ebank-angular' });
auth.init({ onLoad: 'login-required', pkceMethod: 'S256' })
  .then(() => bootstrapApplication(AppComponent))
  .catch(error => { document.body.textContent = 'Connexion indisponible : ' + error; });
