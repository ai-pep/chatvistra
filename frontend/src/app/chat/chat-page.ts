import { Component, effect, inject, input, signal, viewChild } from '@angular/core';
import { Title } from '@angular/platform-browser';

import { ChatStore } from '../core/chat-store';
import { Composer } from './composer';
import { MessageList } from './message-list';
import { Sidebar } from './sidebar';

@Component({
  selector: 'app-chat-page',
  imports: [Sidebar, MessageList, Composer],
  host: { class: 'flex h-full' },
  template: `
    <aside
      class="fixed inset-y-0 left-0 z-30 w-72 -translate-x-full border-r border-zinc-200 transition-transform md:static md:translate-x-0 dark:border-zinc-800"
      [class.translate-x-0]="sidebarOpen()"
    >
      <app-sidebar (navigated)="sidebarOpen.set(false)" />
    </aside>
    @if (sidebarOpen()) {
      <div class="fixed inset-0 z-20 bg-black/40 md:hidden" (click)="sidebarOpen.set(false)"></div>
    }
    <main class="flex min-w-0 flex-1 flex-col">
      <header class="flex items-center gap-2 border-b border-zinc-200 px-4 py-2 dark:border-zinc-800">
        <button
          type="button"
          class="rounded p-2 hover:bg-zinc-100 md:hidden dark:hover:bg-zinc-800"
          aria-label="Open sidebar"
          (click)="sidebarOpen.set(true)"
        >
          <svg viewBox="0 0 24 24" class="size-5" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M4 6h16M4 12h16M4 18h16" stroke-linecap="round" />
          </svg>
        </button>
        <span class="font-semibold">Chatvistra</span>
        <select
          class="ml-2 rounded-lg border border-zinc-200 bg-transparent px-2 py-1 text-sm dark:border-zinc-700"
          aria-label="Model"
          [value]="store.selectedModel()"
          [disabled]="store.streaming()"
          (change)="store.selectModel($any($event.target).value)"
        >
          @for (model of store.models(); track model) {
            <option [value]="model" class="dark:bg-zinc-800">{{ model }}</option>
          }
        </select>
      </header>
      @if (store.error()) {
        <div
          class="mx-auto mt-3 w-full max-w-3xl rounded-lg border border-red-300 bg-red-50 px-4 py-2 text-sm text-red-700 dark:border-red-800 dark:bg-red-950 dark:text-red-300"
          role="alert"
        >
          {{ store.error() }}
        </div>
      }
      <app-message-list class="min-h-0 flex-1" (suggest)="useSuggestion($event)" />
      <app-composer />
    </main>
  `,
})
export class ChatPage {
  protected readonly store = inject(ChatStore);
  private readonly title = inject(Title);
  private readonly composer = viewChild.required(Composer);

  readonly id = input<string>();
  protected readonly sidebarOpen = signal(false);

  constructor() {
    void this.store.init();
    effect(() => void this.store.open(this.id() ?? null));
    effect(() => {
      const conversation = this.store.activeConversation();
      this.title.setTitle(conversation ? `${conversation.title} | Chatvistra` : 'Chatvistra');
    });
  }

  protected useSuggestion(text: string): void {
    this.composer().setText(text);
    this.composer().focus();
  }
}
