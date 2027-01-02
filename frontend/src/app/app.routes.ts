import { Type } from '@angular/core';
import { Routes } from '@angular/router';
import { signedIn } from './core';
import { Landing } from './landing';

const staff = { roles: ['ADMIN', 'TRAINER'] };
const owner = { roles: ['ADMIN'] };
const pages = () => import('./pages');
const member = () => import('./member').then((m) => m.Member);
const page = (path: string, data: object, loadComponent: () => Promise<Type<unknown>>) => ({
  path,
  data,
  canActivate: [signedIn],
  loadComponent,
});
const ledger = (path: string) => ({
  path,
  data: owner,
  canActivate: [signedIn],
  loadComponent: () => pages().then((p) => p.Ledger),
});

export const routes: Routes = [
  { path: '', component: Landing },
  { path: 'login', loadComponent: () => import('./public').then((p) => p.Login) },
  {
    path: 'password',
    loadComponent: () => import('./public').then((p) => p.Password),
    canActivate: [signedIn],
  },
  {
    path: 'app',
    canActivate: [signedIn],
    loadComponent: () => import('./shell').then((s) => s.Shell),
    children: [
      {
        path: 'benefits',
        data: { roles: ['ADMIN', 'MEMBER'] },
        canActivate: [signedIn],
        loadComponent: () => import('./benefits').then((p) => p.Benefits),
      },
      { path: 'workouts', loadComponent: () => import('./workouts').then((w) => w.Workouts) },
      { path: 'training', loadComponent: () => import('./training').then((p) => p.Training) },
      { path: 'home', loadComponent: () => import('./home').then((p) => p.Home) },
      {
        path: 'members',
        data: staff,
        canActivate: [signedIn],
        loadComponent: () => pages().then((p) => p.People),
      },
      {
        path: 'renewals',
        data: owner,
        canActivate: [signedIn],
        loadComponent: () => import('./renewals').then((m) => m.Renewals),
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
      { path: 'classes', loadComponent: () => import('./classes').then((p) => p.Classes) },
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
      page('forecast', owner, () => import('./forecast').then((p) => p.Forecast)),
      page('performance', staff, () => import('./performance').then((p) => p.Performance)),
      page('devices', owner, () => import('./devices').then((p) => p.Devices)),
      page('journeys', owner, () => import('./journeys').then((p) => p.Journeys)),
      page('branding', owner, () => import('./branding').then((p) => p.Branding)),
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
