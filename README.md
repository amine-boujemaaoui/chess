# Chess

[![CI](https://github.com/amine-boujemaaoui/chess/actions/workflows/ci.yml/badge.svg)](https://github.com/amine-boujemaaoui/chess/actions/workflows/ci.yml)

Plateforme d'échecs multijoueur en temps réel, inspirée de Lichess en version réduite.

> Projet en cours de développement.

## Modules

| Module | Rôle |
|---|---|
| `engine` | Règles des échecs en Java pur, sans dépendance : coups légaux (roque, prise en passant, promotion), fin de partie (mat, pat, matériel insuffisant, règle des 50 coups, triple répétition), notations FEN, UCI et SAN, export PGN |
| `game-service` | Application Spring Boot : API REST, authentification JWT, PostgreSQL (migrations Flyway), documentation Swagger, erreurs au format `ProblemDetail` (RFC 9457) |
| `frontend` | Application Angular : connexion et inscription pour l'instant ; salon, échiquier et classement à venir |
| `infra` | Docker Compose pour lancer PostgreSQL en local |

## Prérequis

- Java 21
- Docker, pour PostgreSQL en local et pour les tests d'intégration (Testcontainers)
- Node.js 24, pour le front-end

Maven n'a pas besoin d'être installé : le projet fournit le wrapper Maven (`mvnw`).

## Compiler et lancer les tests

```bash
./mvnw verify        # Linux, macOS
mvnw.cmd verify      # Windows
```

Les tests perft les plus profonds (marqués `slow`, une quinzaine de secondes) sont exclus par défaut. La CI les lance toujours ; pour les lancer en local :

```bash
./mvnw verify -DexcludedGroups=
```

## Lancer le service en local

```bash
cp infra/.env.example infra/.env     # puis remplir POSTGRES_PASSWORD et JWT_SECRET
docker compose -f infra/docker-compose.yml up -d
./mvnw install -DskipTests
./mvnw -pl game-service spring-boot:run
```

`game-service` lit les identifiants de la base dans `infra/.env`, comme Docker Compose. Une fois lancé :

- état du service : http://localhost:8080/actuator/health
- documentation de l'API (Swagger UI) : http://localhost:8080/swagger-ui/index.html

## Lancer le front-end en local

Avec `game-service` lancé sur le port 8080 :

```bash
cd frontend
npm install
npm start          # http://localhost:4200
npx ng test        # tests unitaires (Vitest)
```

En développement, `ng serve` redirige `/api` et `/ws` vers `http://localhost:8080` (`frontend/proxy.conf.json`) : le navigateur ne parle qu'à une seule origine, sans configuration CORS côté serveur.

## Authentification

| Route | Accès | Rôle |
|---|---|---|
| `POST /api/auth/register` | public | crée un compte joueur (`username`, `password`) et renvoie un jeton |
| `POST /api/auth/login` | public | renvoie un jeton |
| `GET /api/players/me` | jeton | profil du joueur connecté, avec son classement |

Les routes protégées attendent l'en-tête `Authorization: Bearer <jeton>`. Le jeton est un JWT signé (HS256) avec `JWT_SECRET`, valable 24 heures. Les mots de passe sont hachés avec BCrypt. Les rôles sont `PLAYER`, attribué à l'inscription, et `ADMIN`, qui donne accès aux routes `/api/admin/**`.

Dans Swagger UI, le bouton « Authorize » permet de coller un jeton pour essayer les routes protégées.

## Parties

| Route | Rôle |
|---|---|
| `POST /api/games` | lance un défi : `{"timeControl": "5+0", "color": "WHITE"}` ; couleur `WHITE`, `BLACK` ou `RANDOM` (par défaut) |
| `GET /api/games/open` | défis en attente d'un adversaire, du plus ancien au plus récent |
| `POST /api/games/{id}/join` | accepte un défi : la partie commence |
| `GET /api/games/{id}` | état de la partie : joueurs, position FEN, trait, temps restants, coups en UCI et SAN, résultat |
| `POST /api/games/{id}/moves` | joue un coup : `{"uci": "e2e4"}` |
| `POST /api/games/{id}/resign` | abandonne : l'adversaire gagne |
| `POST /api/games/{id}/draw/offer` | propose la nulle ; si l'adversaire l'avait déjà proposée, la nulle est conclue |
| `POST /api/games/{id}/draw/accept` | accepte la nulle proposée par l'adversaire |
| `POST /api/games/{id}/draw/decline` | refuse la nulle proposée par l'adversaire |
| `GET /api/players/{id}/games` | historique d'un joueur, de la partie la plus récente à la plus ancienne |

Toutes ces routes exigent un jeton. Les listes sont paginées (`?page=0&size=20`, 100 au plus par page).

Le serveur fait foi : chaque coup est validé par le moteur avant d'être enregistré. Le serveur rejoue la partie depuis ses coups enregistrés, vérifie que c'est bien le tour du joueur, puis détecte la fin de partie. Une partie est protégée par un verrou optimiste : si deux requêtes la modifient en même temps, la seconde reçoit un `409 Conflict`.

| Erreur | Statut |
|---|---|
| coup mal écrit | 400 |
| joueur extérieur à la partie | 403 |
| partie ou joueur introuvable | 404 |
| pas son tour, partie pas commencée ou terminée, défi déjà accepté, modification simultanée | 409 |
| coup illégal dans la position | 422 |

## Pendules

Cadences proposées : `3+2`, `5+0`, `10+0` et `15+10` (minutes par joueur + secondes ajoutées après chaque coup).

Le temps est calculé par le serveur, jamais par le client. La pendule des blancs démarre quand l'adversaire rejoint le défi. À chaque coup, le serveur retire au joueur le temps écoulé depuis le début de son tour, puis ajoute l'incrément. Chaque réponse donne le temps restant des deux joueurs à l'instant présent (`whiteTimeMs`, `blackTimeMs`).

La perte au temps est détectée par le serveur, même si le joueur fautif est déconnecté : une tâche planifiée vérifie chaque seconde les heures limites enregistrées en base. Un coup arrivé après l'heure limite est refusé (`409`), et la perte au temps est enregistrée. Si l'adversaire n'a plus de quoi mater (roi seul, ou roi et une pièce mineure face à un roi seul), la partie est nulle.

## Classement

Chaque joueur a un classement Elo, qui part de 1500. À la fin de chaque partie, quelle qu'en soit la raison (mat, pat, nulle, abandon ou perte au temps), les deux classements sont mis à jour dans la même transaction que le résultat :

- score attendu : `E = 1 / (1 + 10^((Rb − Ra) / 400))` ;
- variation : `K × (score − E)`, arrondie, où le score vaut 1, 0,5 ou 0 ;
- `K` vaut 40 pendant les 30 premières parties d'un joueur, puis 20.

Chaque partie garde la variation de classement de ses deux joueurs (`whiteRatingChange`, `blackRatingChange`). Les joueurs sont verrouillés en base pendant le calcul : deux parties d'un même joueur qui se terminent en même temps ne font perdre aucune mise à jour.

| Route | Rôle |
|---|---|
| `GET /api/players/ranking` | classement des joueurs qui ont terminé au moins une partie, du meilleur au moins bon, paginé |

## Temps réel

Les parties se jouent aussi en WebSocket, avec le protocole STOMP, sur `ws://localhost:8080/ws`. Le jeton JWT est envoyé dans l'en-tête `Authorization: Bearer <jeton>` de la trame `CONNECT` ; sans jeton valide, la connexion est refusée.

| Destination | Sens | Rôle |
|---|---|---|
| `/topic/games/{id}` | abonnement | état complet de la partie, diffusé à chaque changement, y compris ceux faits en REST |
| `/app/games/{id}` | abonnement | état actuel, envoyé une fois : un joueur qui se reconnecte reprend la partie |
| `/user/queue/errors` | abonnement | erreurs au format `ProblemDetail`, envoyées au seul joueur concerné |
| `/app/games/{id}/moves` | envoi | joue un coup : `{"uci": "e2e4"}` |
| `/app/games/{id}/resign` | envoi | abandonne |
| `/app/games/{id}/draw/offer`, `/accept`, `/decline` | envoi | propose, accepte ou refuse la nulle |

Les règles sont les mêmes qu'en REST, car les deux passent par le même service. Un changement n'est diffusé qu'après son enregistrement en base. Une proposition de nulle tombe dès qu'un coup est joué. Un client ne peut publier que sur `/app/...`, jamais directement sur une partie.

## Licence

[MIT](LICENSE)
