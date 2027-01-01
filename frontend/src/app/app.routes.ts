import { Routes } from '@angular/router';
import { signedIn } from './core';
import { Landing } from './landing';
import { Login, Password } from './public';

const staff = { roles: ['ADMIN', 'TRAINER'] };
const owner = { roles: ['ADMIN'] };
const pages = () => import('./pages');
const member = () => import('./member').then((m) => m.Member);
const ledger = (path: string) => ({
  path,
  data: owner,
  canActivate: [signedIn],
  loadComponent: () => pages().then((p) => p.Ledger),
});

export const routes: Routes = [
  { path: '', component: Landing },
  { path: 'login', component: Login },
  { path: 'password', component: Password, canActivate: [signedIn] },
  {
    path: 'app',
    canActivate: [signedIn],
    loadComponent: () => import('./shell').then((s) => s.Shell),
    children: [
      { path: 'training', loadComponent: () => import('./training').then((p) => p.Training) },
      { path: 'home', loadComponent: () => import('./home').then((p) => p.Home) },
      {
        path: 'members',
        data: staff,
        canActivate: [signedIn],
        loadComponent: () => pages().then((p) => p.People),
      },
      { path: 'members/:id', data: staff, canActivate: [signedIn], loadComponent: member },
      {
        path: 'me/:tab',
        data: { roles: ['MEMBER'] },
        canActivate: [signedIn],
        loadComponent: member,
      },
      {
        path: 'trainers',
        data: owner,
        canActivate: [signedIn],
        loadComponent: () => pages().then((p) => p.People),
      },
      {
        path: 'templates',
        data: staff,
        canActivate: [signedIn],
        loadComponent: () => pages().then((p) => p.Templates),
      },
      { path: 'gate', loadComponent: () => import('./gate').then((c) => c.Gate) },
      { path: 'classes', loadComponent: () => pages().then((p) => p.Classes) },
      {
        path: 'business',
        data: owner,
        canActivate: [signedIn],
        loadComponent: () => import('./business').then((p) => p.Business),
      },
      {
        path: 'follow-ups',
        data: owner,
        canActivate: [signedIn],
        loadComponent: () => import('./business').then((p) => p.Business),
      },
      {
        path: 'control',
        data: owner,
        canActivate: [signedIn],
        loadComponent: () => import('./control').then((p) => p.Control),
      },
      {
        path: 'payroll',
        data: staff,
        canActivate: [signedIn],
        loadComponent: () => import('./payroll').then((p) => p.Payroll),
      },
      {
        path: 'routine',
        data: { roles: ['MEMBER'] },
        canActivate: [signedIn],
        loadComponent: () => import('./routine').then((p) => p.RoutinePage),
      },
      ledger('payments'),
      ledger('expenses'),
      ledger('memberships'),
      {
        path: 'leads',
        data: owner,
        canActivate: [signedIn],
        loadComponent: () => import('./enquiries').then((c) => c.Enquiries),
      },
      ledger('announcements'),
      { path: '', pathMatch: 'full', redirectTo: 'home' },
    ],
  },
  { path: '**', redirectTo: '' },
];
