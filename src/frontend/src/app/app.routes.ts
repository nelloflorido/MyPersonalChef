import { Routes } from '@angular/router';
import { guestGuard, roleGuard } from './core/auth/auth.guards';

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [guestGuard],
    title: 'Accedi - MyPersonalChef',
    loadComponent: () => import('./features/auth/login/login.page').then((m) => m.LoginPage),
  },
  {
    path: 'registrazione',
    canActivate: [guestGuard],
    title: 'Registrati - MyPersonalChef',
    loadComponent: () =>
      import('./features/auth/register/register.page').then((m) => m.RegisterPage),
  },
  {
    path: 'chef/dashboard',
    canActivate: [roleGuard('CHEF')],
    title: 'Dashboard chef - MyPersonalChef',
    loadComponent: () =>
      import('./features/chef/dashboard/chef-dashboard.page').then((m) => m.ChefDashboardPage),
  },
  {
    path: 'admin',
    canActivate: [roleGuard('ADMIN')],
    title: 'Amministrazione - MyPersonalChef',
    loadComponent: () =>
      import('./features/admin/admin-home.page').then((m) => m.AdminHomePage),
  },
  {
    path: '',
    pathMatch: 'full',
    canActivate: [roleGuard('CLIENTE')],
    title: 'MyPersonalChef',
    loadComponent: () => import('./features/home/home.page').then((m) => m.HomePage),
  },
  { path: '**', redirectTo: '' },
];
