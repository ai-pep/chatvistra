import { Routes } from '@angular/router';

import { ChatPage } from './chat/chat-page';

export const routes: Routes = [
  { path: '', component: ChatPage, title: 'Chatvistra' },
  { path: 'c/:id', component: ChatPage, title: 'Chatvistra' },
  { path: '**', redirectTo: '' },
];
