import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Login } from './login';

describe('Login', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [Login],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function fillAndSubmit(username: string, password: string): Promise<ComponentFixture<Login>> {
    const fixture = TestBed.createComponent(Login);
    const page = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
    type('#username', username, page);
    type('#password', password, page);
    page.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
    return fixture;
  }

  function type(selector: string, value: string, page: HTMLElement): void {
    const input = page.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  it('shows the server message when credentials are wrong', async () => {
    const fixture = await fillAndSubmit('alice', 'wrong-password');

    http.expectOne('/api/auth/login').flush(
      { status: 401, detail: "Nom d'utilisateur ou mot de passe incorrect." },
      { status: 401, statusText: 'Unauthorized' },
    );
    await fixture.whenStable();

    const alert = (fixture.nativeElement as HTMLElement).querySelector('[role="alert"]');
    expect(alert?.textContent).toContain('mot de passe incorrect');
  });

  it('goes to the home page after a successful login', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    await fillAndSubmit('alice', 'password123');

    http.expectOne('/api/auth/login').flush({ accessToken: 'jwt', tokenType: 'Bearer', expiresIn: 86400 });
    http.expectOne('/api/players/me').flush({ id: 1, username: 'alice', role: 'PLAYER', rating: 1500 });

    expect(navigate).toHaveBeenCalledWith(['/']);
  });

  it('does not send an empty form', async () => {
    await fillAndSubmit('', '');

    http.expectNone('/api/auth/login');
  });
});
