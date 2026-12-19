import { Routes } from '@angular/router';

import { LoginPage } from './auth/login-page';
import { ChatPage } from './chat/chat-page';
import { authGuard, guestGuard } from './core/auth';

export const routes: Routes = [
  { path: 'login', component: LoginPage, canActivate: [guestGuard], title: 'Log in | Chatvistra' },
  { path: '', component: ChatPage, canActivate: [authGuard], title: 'Chatvistra' },
  { path: 'c/:id', component: ChatPage, canActivate: [authGuard], title: 'Chatvistra' },
  { path: '**', redirectTo: '' },
];
