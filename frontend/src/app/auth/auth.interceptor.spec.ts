import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';

describe('authInterceptor', () => {
  let http: HttpClient;
  let server: HttpTestingController;

  function setUp(token: string | null): void {
    localStorage.clear();
    if (token) {
      localStorage.setItem('chess.accessToken', token);
    }
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    server = TestBed.inject(HttpTestingController);
  }

  afterEach(() => server.verify());

  it('adds the token to API calls', () => {
    setUp('jwt');

    http.get('/api/games/open').subscribe();

    expect(server.expectOne('/api/games/open').request.headers.get('Authorization')).toBe('Bearer jwt');
  });

  it('sends no token when the player is not logged in', () => {
    setUp(null);

    http.get('/api/games/open').subscribe();

    expect(server.expectOne('/api/games/open').request.headers.has('Authorization')).toBe(false);
  });

  it('logs out and goes back to the login page when the token is refused', () => {
    setUp('expired');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    http.get('/api/players/me').subscribe({ error: () => undefined });
    server.expectOne('/api/players/me').flush({ status: 401 }, { status: 401, statusText: 'Unauthorized' });

    expect(TestBed.inject(AuthService).isAuthenticated()).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });
});
