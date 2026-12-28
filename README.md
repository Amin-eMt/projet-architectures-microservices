# E-Bank — suite V3

Projet Spring Boot 4 / Angular 21. Les services existants (clients, comptes, Eureka, passerelle et bot) sont complétés par le crédit, Kafka Streams et Spring Batch. La configuration Docker inclut Keycloak et Kafka.

## Captures d'écran

Ces captures montrent l'application locale avec des données fictives créées par les scénarios de démonstration.

### Espace client : demandes Angular et Telegram

![Espace client E-Bank avec formulaire de crédit et demandes](docs/screenshots/espace-client.jpg)

### Tableau de bord conseiller : crédits et opérations Kafka

![Tableau de bord conseiller avec indicateurs de crédit et statistiques Kafka](docs/screenshots/tableau-conseiller.jpg)

### Relevé mensuel : soldes, totaux et opérations

![Détail du relevé mensuel dans l'espace client](docs/screenshots/releve-mensuel.jpg)

## Lancement

Prérequis : Java 21, Node.js 22+, Maven Wrapper et Docker Desktop avec Compose. Depuis la racine :

```powershell
pwsh -File scripts/build.ps1
docker compose up -d --build
```

Ouvrir l'interface sur <http://localhost:4200>. La passerelle est sur `http://localhost:18099` et Keycloak sur `http://localhost:8088`. Le premier démarrage peut prendre quelques minutes. Les données des comptes et du crédit sont conservées dans des volumes Docker.

Après démarrage, `pwsh -File scripts/smoke.ps1` vérifie les dépôts, les droits, la décision, l'absence de doublon de relevé et les indicateurs Kafka. `node scripts/mcp-smoke.mjs` simule un utilisateur Telegram et vérifie l'association, l'absence de dépôt avant confirmation, le dépôt par MCP et le suivi.

Pour activer Telegram, renseigner `TELEGRAM_TOKEN`, `OPENAI_API_KEY` et `DISCORD_BOT_TOKEN` dans un fichier `.env`, ainsi qu'un secret commun `CREDIT_BOT_SECRET` (long et aléatoire), puis lancer :

```powershell
docker compose --profile bot up -d --build
```

Le bot Telegram utilise `/lier CODE`, `/credit`, `/annuler`, `CONFIRMER` et `/statut`. Le dépôt ne se fait qu'après `CONFIRMER`. Le bot appelle l'outil MCP `submitConfirmedCredit` du service de crédit. L'extension choisie est le suivi `/statut` via l'outil MCP `listTelegramCredits`.

## Comptes de démonstration

| Utilisateur | Mot de passe | Rôle | Compte bancaire |
| --- | --- | --- | --- |
| `client1` | `client123` | Client | `DEMO-CLIENT-1` |
| `client2` | `client123` | Client | `DEMO-CLIENT-2` |
| `conseiller` | `conseiller123` | Conseiller, administrateur | tous |

Ces identifiants sont destinés uniquement à la démonstration locale. Le sujet (`sub`) Keycloak identifie le propriétaire des demandes et relevés. Les données fictives ne sont créées que si la base des comptes est vide.

## Activité pratique 5 : OAuth2, OIDC et Keycloak

La configuration reproductible est dans `keycloak/ebank-realm.json`. Docker démarre Keycloak 26 (le cours utilise Keycloak 19) avec un administrateur local `admin` / `admin`, le realm `ebank`, les rôles `CLIENT`, `CONSEILLER`, `ADMIN`, les trois utilisateurs du tableau ci-dessus et deux clients OIDC. `ebank-angular` est public et utilise Authorization Code avec PKCE dans Angular. `ebank-postman` est confidentiel, avec compte de service et secret **de démonstration uniquement** `ebank-demo-secret` pour tester Client Credentials. Les jetons d'accès expirent après 300 secondes ; la session est configurée à 1800 secondes. Pour rejouer l'import après une modification du fichier, recréer uniquement le conteneur Keycloak : `docker compose up -d --force-recreate keycloak`.

Importer `postman/E-Bank-AP5.postman_collection.json` dans Postman et exécuter les requêtes dans l'ordre : connexion par mot de passe, renouvellement avec le Refresh Token, authentification avec Client ID et Client Secret, puis tests des droits client et conseiller. Postman conserve les jetons dans les variables de la collection. Pour examiner les claims sans copier les jetons vers un site externe, exécuter `pwsh -File scripts/security-ap5.ps1` : le script lit localement `iss`, `sub`, `typ`, les rôles et les durées, puis vérifie les réponses API 401, 403 et 200. Ne jamais utiliser ces identifiants de démonstration en production.

## Scénario à vérifier

1. Connecter `client1` dans Angular, déposer une demande et noter sa référence.
2. Générer un code d'association dans Angular. Envoyer `/lier CODE` au bot Telegram avec le même utilisateur Telegram. Envoyer `/credit`, le montant, puis la durée. Vérifier qu'avant `CONFIRMER`, aucune deuxième demande n'apparaît. Envoyer `CONFIRMER` et noter la référence.
3. Connecter `conseiller`. Les deux demandes figurent dans la liste. Accepter ou refuser la demande Telegram en saisissant un motif. Vérifier les compteurs, le délai moyen et le filtre par date.
4. Revenir sur `client1` : le statut est mis à jour. Le bot répond à `/statut` avec les demandes de ce client. `client2` ne voit aucune demande de `client1` ; un accès direct à `/credit-service/credits/{reference}` avec son jeton reçoit `403`. Un jeton client ne peut pas appeler `/credit-service/credits/stats` ou décider (`403`).
5. Avec `conseiller`, créer un débit et un crédit sur `DEMO-CLIENT-1` via `POST /ebank-service/accounts/DEMO-CLIENT-1/operations` (corps `{"type":"DEBIT","amount":100}` puis `{"type":"CREDIT","amount":50}`). Les totaux Kafka Streams apparaissent dans le tableau de bord, actualisé toutes les 5 secondes.
6. Dans Angular conseiller, choisir le mois et générer les relevés. Dans l'espace client, sélectionner le compte proposé automatiquement, ouvrir le détail du relevé puis télécharger le CSV. Relancer le job pour le même mois : la contrainte unique `compte + mois` garde un seul relevé ; les totaux sont recalculés si de nouvelles opérations ont été enregistrées avant cette relance.

Toutes les routes Angular passent par la passerelle Eureka, préfixées par le nom du service (`/credit-service`, `/ebank-service`, `/analytics-service`). Les API de crédit, d'opérations, de relevés et de statistiques appliquent les rôles côté serveur. Les relevés vérifient aussi le propriétaire du compte.

## Architecture

```mermaid
flowchart LR
  Angular -->|OIDC / PKCE| Keycloak
  Angular -->|Bearer JWT| Gateway
  Gateway --> Credit[Service crédit]
  Gateway --> Ebank[Service comptes]
  Gateway --> Analytics[Service analyse]
  Telegram --> Bot
  Bot -->|association du compte| Credit
  Bot -->|MCP, après confirmation| Credit
  Credit --> CreditDB[(Base crédit)]
  Ebank -->|opération enregistrée| Kafka
  Kafka -->|Kafka Streams| Analytics
  Ebank -->|Spring Batch mensuel| Statements[(Relevés)]
  Keycloak -.->|validation JWT| Credit
  Keycloak -.->|validation JWT| Ebank
  Keycloak -.->|validation JWT| Analytics
```

Le secret interne protège les outils MCP de crédit. La passerelle transmet le jeton JWT, puis chaque service vérifie l'identité et les rôles. Le traitement Batch est déclenché par le conseiller via `POST /ebank-service/statements/jobs/YYYY-MM`.
