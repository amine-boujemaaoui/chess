import { Component, inject } from '@angular/core';
import { AuthService } from '../auth/auth.service';

@Component({
  selector: 'app-home',
  template: `
    <main class="page">
      @if (auth.player(); as player) {
        <section class="card">
          <h1>Bonjour {{ player.username }}</h1>
          <p>Classement : <strong>{{ player.rating }}</strong> · Parties terminées : {{ player.gamesPlayed }}</p>
        </section>
      }
    </main>
  `,
})
export class Home {
  protected readonly auth = inject(AuthService);
}
