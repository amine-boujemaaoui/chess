import { Routes } from '@angular/router';
import { authGuard, guestGuard } from './auth/auth.guards';
import { Login } from './auth/login';
import { Register } from './auth/register';
import { Home } from './home/home';

export const routes: Routes = [
  { path: '', component: Home, canActivate: [authGuard], title: 'Chess' },
  { path: 'login', component: Login, canActivate: [guestGuard], title: 'Connexion · Chess' },
  { path: 'register', component: Register, canActivate: [guestGuard], title: 'Créer un compte · Chess' },
  { path: '**', redirectTo: '' },
];
