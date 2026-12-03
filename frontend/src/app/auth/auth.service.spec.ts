import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthService } from './auth.service';
import { Player } from './player';

const ALICE: Player = {
  id: 1,
  username: 'alice',
  role: 'PLAYER',
  rating: 1500,
  gamesPlayed: 0,
  createdAt: '2026-12-01T10:00:00Z',
};

describe('AuthService', () => {
  let auth: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('stores the token and loads the player after login', () => {
    let loaded: Player | undefined;
    auth.login('alice', 'password123').subscribe((player) => (loaded = player));

    const login = http.expectOne('/api/auth/login');
    expect(login.request.body).toEqual({ username: 'alice', password: 'password123' });
    login.flush({ accessToken: 'jwt', tokenType: 'Bearer', expiresIn: 86400 });
    http.expectOne('/api/players/me').flush(ALICE);

    expect(loaded).toEqual(ALICE);
    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.player()).toEqual(ALICE);
    expect(localStorage.getItem('chess.accessToken')).toBe('jwt');
  });

  it('registers then loads the player', () => {
    auth.register('alice', 'password123').subscribe();

    http.expectOne('/api/auth/register').flush({ accessToken: 'jwt', tokenType: 'Bearer', expiresIn: 86400 });
    http.expectOne('/api/players/me').flush(ALICE);

    expect(auth.player()?.username).toBe('alice');
  });

  it('forgets the token and the player on logout', () => {
    auth.login('alice', 'password123').subscribe();
    http.expectOne('/api/auth/login').flush({ accessToken: 'jwt', tokenType: 'Bearer', expiresIn: 86400 });
    http.expectOne('/api/players/me').flush(ALICE);

    auth.logout();

    expect(auth.isAuthenticated()).toBe(false);
    expect(auth.player()).toBeNull();
    expect(localStorage.getItem('chess.accessToken')).toBeNull();
  });

  it('does not call the server to restore a session without token', () => {
    let restored: Player | null | undefined;
    auth.restoreSession().subscribe((player) => (restored = player));

    expect(restored).toBeNull();
  });
});
