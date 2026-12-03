import { Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { errorMessage } from '../core/api-error';
import { AuthService } from './auth.service';

/** Mêmes règles que le serveur, pour signaler une erreur avant l'envoi. */
const USERNAME_PATTERN = /^[A-Za-z0-9_-]{3,20}$/;
const PASSWORD_MIN_LENGTH = 8;

function passwordsMatch(group: AbstractControl): ValidationErrors | null {
  return group.get('password')?.value === group.get('confirmation')?.value ? null : { passwordsMismatch: true };
}

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <main class="auth-page">
      <form class="card auth-card" [formGroup]="form" (ngSubmit)="submit()">
        <h1>Créer un compte</h1>

        <label for="username">Nom d'utilisateur</label>
        <input id="username" formControlName="username" autocomplete="username" aria-describedby="username-hint" />
        <small id="username-hint" [class.field-error]="isInvalid('username')">
          De 3 à 20 caractères : lettres non accentuées, chiffres, tirets ou tirets bas.
        </small>

        <label for="password">Mot de passe</label>
        <input
          id="password"
          type="password"
          formControlName="password"
          autocomplete="new-password"
          aria-describedby="password-hint"
        />
        <small id="password-hint" [class.field-error]="isInvalid('password')">Au moins 8 caractères.</small>

        <label for="confirmation">Confirmer le mot de passe</label>
        <input id="confirmation" type="password" formControlName="confirmation" autocomplete="new-password" />
        @if (form.hasError('passwordsMismatch') && form.controls.confirmation.touched) {
          <small class="field-error">Les deux mots de passe sont différents.</small>
        }

        @if (error()) {
          <p class="form-error" role="alert">{{ error() }}</p>
        }

        <button type="submit" [disabled]="form.invalid || submitting()">Créer le compte</button>
        <p class="auth-switch">Déjà un compte ? <a routerLink="/login">Se connecter</a></p>
      </form>
    </main>
  `,
})
export class Register {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly form = inject(NonNullableFormBuilder).group(
    {
      username: ['', [Validators.required, Validators.pattern(USERNAME_PATTERN)]],
      password: ['', [Validators.required, Validators.minLength(PASSWORD_MIN_LENGTH)]],
      confirmation: ['', Validators.required],
    },
    { validators: passwordsMatch },
  );
  protected readonly error = signal<string | null>(null);
  protected readonly submitting = signal(false);

  protected isInvalid(field: 'username' | 'password'): boolean {
    const control = this.form.controls[field];
    return control.invalid && control.touched;
  }

  protected submit(): void {
    if (this.form.invalid) {
      return;
    }
    const { username, password } = this.form.getRawValue();
    this.submitting.set(true);
    this.error.set(null);
    this.auth.register(username, password).subscribe({
      next: () => void this.router.navigate(['/']),
      error: (error: unknown) => {
        this.error.set(errorMessage(error));
        this.submitting.set(false);
      },
    });
  }
}
