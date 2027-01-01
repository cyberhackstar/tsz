import { Routes } from '@angular/router';
import { signedIn } from './core';
import { Landing, Login, Password } from './public';

const staff = { roles: ['ADMIN', 'TRAINER'] };
const owner = { roles: ['ADMIN'] };
const pages = () => import('./pages');
const member = () => import('./member').then(m => m.Member);
const ledger = (path: string) => ({ path, data: owner, canActivate: [signedIn], loadComponent: () => pages().then(p => p.Ledger) });

export const routes: Routes = [
  { path: '', component: Landing },
  { path: 'login', component: Login },
  { path: 'password', component: Password, canActivate: [signedIn] },
  {
    path: 'app', canActivate: [signedIn], loadComponent: () => import('./shell').then(s => s.Shell),
    children: [
      { path: 'home', loadComponent: () => pages().then(p => p.Home) },
      { path: 'members', data: staff, canActivate: [signedIn], loadComponent: () => pages().then(p => p.People) },
      { path: 'members/:id', data: staff, canActivate: [signedIn], loadComponent: member },
      { path: 'me/:tab', data: { roles: ['MEMBER'] }, canActivate: [signedIn], loadComponent: member },
      { path: 'trainers', data: owner, canActivate: [signedIn], loadComponent: () => pages().then(p => p.People) },
      { path: 'templates', data: staff, canActivate: [signedIn], loadComponent: () => pages().then(p => p.Templates) },
      { path: 'classes', loadComponent: () => pages().then(p => p.Classes) },
      ledger('payments'), ledger('expenses'), ledger('memberships'), ledger('leads'), ledger('announcements'),
      { path: '', pathMatch: 'full', redirectTo: 'home' },
    ],
  },
  { path: '**', redirectTo: '' },
];
