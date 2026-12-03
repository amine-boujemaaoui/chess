import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterOutlet } from '@angular/router';
import { AuthService } from './auth/auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink],
  template: `
    <header class="app-header">
      <a class="brand" routerLink="/">♞ Chess</a>
      @if (auth.player(); as player) {
        <nav class="account">
          <span>{{ player.username }} <span class="rating">({{ player.rating }})</span></span>
          <button type="button" class="link-button" (click)="logout()">Se déconnecter</button>
        </nav>
      }
    </header>
    <router-outlet />
  `,
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected logout(): void {
    this.auth.logout();
    void this.router.navigate(['/login']);
  }
}
