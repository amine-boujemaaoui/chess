import { Component } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink],
  template: `
    <header class="app-header">
      <a class="brand" routerLink="/">♞ Chess</a>
    </header>
    <router-outlet />
  `,
})
export class App {}
