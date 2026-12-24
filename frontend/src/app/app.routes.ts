import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', loadComponent: () => import('./features/lobby/lobby.page').then((m) => m.LobbyPage) },
  {
    path: 'campanhas/:campaignId',
    loadComponent: () => import('./features/campaign/campaign.page').then((m) => m.CampaignPage),
  },
  { path: 'mesa/:sceneId', loadComponent: () => import('./features/table/table.page').then((m) => m.TablePage) },
  { path: 'exibicao', loadComponent: () => import('./features/display/display.page').then((m) => m.DisplayPage) },
  {
    path: 'exibicao/:sceneId',
    loadComponent: () => import('./features/display/display.page').then((m) => m.DisplayPage),
  },
  { path: '**', redirectTo: '' },
];
