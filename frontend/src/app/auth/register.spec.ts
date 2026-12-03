import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Register } from './register';

describe('Register', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Register>;
  let page: HTMLElement;

  beforeEach(async () => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [Register],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Register);
    page = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  async function fill(username: string, password: string, confirmation: string): Promise<void> {
    for (const [selector, value] of [['#username', username], ['#password', password], ['#confirmation', confirmation]]) {
      const input = page.querySelector<HTMLInputElement>(selector)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
      input.dispatchEvent(new Event('blur'));
    }
    await fixture.whenStable();
  }

  function submitButton(): HTMLButtonElement {
    return page.querySelector<HTMLButtonElement>('button[type="submit"]')!;
  }

  it('accepts a valid account and sends it to the server', async () => {
    await fill('alice', 'password123', 'password123');
    expect(submitButton().disabled).toBe(false);

    page.querySelector('form')!.dispatchEvent(new Event('submit'));

    expect(http.expectOne('/api/auth/register').request.body).toEqual({ username: 'alice', password: 'password123' });
  });

  it.each([
    ['a!', 'password123', 'password123'],
    ['alice', 'short', 'short'],
    ['alice', 'password123', 'password456'],
  ])('refuses %s / %s / %s before contacting the server', async (username, password, confirmation) => {
    await fill(username, password, confirmation);

    expect(submitButton().disabled).toBe(true);
  });

  it('explains that the two passwords differ', async () => {
    await fill('alice', 'password123', 'password456');

    expect(page.textContent).toContain('Les deux mots de passe sont différents.');
  });
});
