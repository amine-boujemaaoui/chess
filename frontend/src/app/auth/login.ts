import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { errorMessage } from '../core/api-error';
import { AuthService } from './auth.service';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <main class="auth-page">
      <form class="card auth-card" [formGroup]="form" (ngSubmit)="submit()">
        <h1>Connexion</h1>

        <label for="username">Nom d'utilisateur</label>
        <input id="username" formControlName="username" autocomplete="username" />

        <label for="password">Mot de passe</label>
        <input id="password" type="password" formControlName="password" autocomplete="current-password" />

        @if (error()) {
          <p class="form-error" role="alert">{{ error() }}</p>
        }

        <button type="submit" [disabled]="form.invalid || submitting()">Se connecter</button>
        <p class="auth-switch">Pas encore de compte ? <a routerLink="/register">Créer un compte</a></p>
      </form>
    </main>
  `,
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly form = inject(NonNullableFormBuilder).group({
    username: ['', Validators.required],
    password: ['', Validators.required],
  });
  protected readonly error = signal<string | null>(null);
  protected readonly submitting = signal(false);

  protected submit(): void {
    if (this.form.invalid) {
      return;
    }
    const { username, password } = this.form.getRawValue();
    this.submitting.set(true);
    this.error.set(null);
    this.auth.login(username, password).subscribe({
      next: () => void this.router.navigate(['/']),
      error: (error: unknown) => {
        this.error.set(errorMessage(error));
        this.submitting.set(false);
      },
    });
  }
}
