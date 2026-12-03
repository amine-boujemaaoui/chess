import { HttpClient } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { catchError, Observable, of, switchMap, tap } from 'rxjs';
import { Player, TokenResponse } from './player';

const TOKEN_KEY = 'chess.accessToken';

/** Jeton d'accès et joueur connecté. Le jeton est gardé dans le navigateur entre deux visites. */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly tokenState = signal<string | null>(localStorage.getItem(TOKEN_KEY));
  private readonly playerState = signal<Player | null>(null);

  readonly token = this.tokenState.asReadonly();
  readonly player = this.playerState.asReadonly();
  readonly isAuthenticated = computed(() => this.tokenState() !== null);

  login(username: string, password: string): Observable<Player> {
    return this.authenticate('/api/auth/login', { username, password });
  }

  register(username: string, password: string): Observable<Player> {
    return this.authenticate('/api/auth/register', { username, password });
  }

  /** Au démarrage de l'application, recharge le joueur si un jeton est déjà enregistré. */
  restoreSession(): Observable<Player | null> {
    if (!this.isAuthenticated()) {
      return of(null);
    }
    return this.loadPlayer().pipe(catchError(() => of(null)));
  }

  logout(): void {
    localStorage.removeItem(TOKEN_KEY);
    this.tokenState.set(null);
    this.playerState.set(null);
  }

  private authenticate(url: string, credentials: { username: string; password: string }): Observable<Player> {
    return this.http.post<TokenResponse>(url, credentials).pipe(
      tap((response) => {
        localStorage.setItem(TOKEN_KEY, response.accessToken);
        this.tokenState.set(response.accessToken);
      }),
      switchMap(() => this.loadPlayer()),
    );
  }

  private loadPlayer(): Observable<Player> {
    return this.http.get<Player>('/api/players/me').pipe(tap((player) => this.playerState.set(player)));
  }
}
