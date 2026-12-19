import { Component, computed, inject, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AuthService } from '../core/auth';
import { ChatStore } from '../core/chat-store';
import { Conversation } from '../core/models';
import { ThemeService } from '../core/theme';

interface Group {
  label: string;
  items: Conversation[];
}

@Component({
  selector: 'app-sidebar',
  imports: [RouterLink],
  template: `
    <nav class="flex h-full flex-col bg-zinc-50 p-3 dark:bg-zinc-950" aria-label="Chats">
      <a
        routerLink="/"
        class="mb-4 flex items-center gap-2 rounded-lg px-3 py-2 font-medium hover:bg-zinc-200 dark:hover:bg-zinc-800"
        (click)="navigated.emit()"
      >
        <svg viewBox="0 0 24 24" class="size-5" fill="none" stroke="currentColor" stroke-width="2">
          <path d="M12 5v14M5 12h14" stroke-linecap="round" />
        </svg>
        New chat
      </a>
      <div class="flex-1 space-y-4 overflow-y-auto">
        @for (group of groups(); track group.label) {
          <section>
            <h2 class="px-3 pb-1 text-xs font-semibold text-zinc-500">{{ group.label }}</h2>
            <ul>
              @for (conversation of group.items; track conversation.id) {
                <li class="group relative">
                  @if (editingId() === conversation.id) {
                    <input
                      class="w-full rounded-lg border border-zinc-300 bg-white px-3 py-2 text-sm dark:border-zinc-700 dark:bg-zinc-900"
                      aria-label="Chat title"
                      [value]="conversation.title"
                      (keydown.enter)="saveTitle(conversation.id, $any($event.target).value)"
                      (keydown.escape)="editingId.set(null)"
                      (blur)="saveTitle(conversation.id, $any($event.target).value)"
                      autofocus
                    />
                  } @else {
                    <a
                      [routerLink]="['/c', conversation.id]"
                      class="block truncate rounded-lg px-3 py-2 pr-16 text-sm hover:bg-zinc-200 dark:hover:bg-zinc-800"
                      [class.bg-zinc-200]="conversation.id === store.activeId()"
                      [class.dark:bg-zinc-800]="conversation.id === store.activeId()"
                      [title]="conversation.title"
                      (click)="navigated.emit()"
                    >
                      {{ conversation.title }}
                    </a>
                    <div class="absolute top-1 right-1 flex gap-1 pointer-fine:hidden pointer-fine:group-hover:flex pointer-fine:group-focus-within:flex">
                      <button
                        type="button"
                        class="rounded p-1 text-zinc-500 hover:text-zinc-900 dark:hover:text-white"
                        [attr.aria-label]="'Rename ' + conversation.title"
                        (click)="editingId.set(conversation.id)"
                      >
                        <svg viewBox="0 0 24 24" class="size-4" fill="none" stroke="currentColor" stroke-width="2">
                          <path d="M4 20h4L19 9l-4-4L4 16v4z" stroke-linejoin="round" />
                        </svg>
                      </button>
                      <button
                        type="button"
                        class="rounded p-1 text-zinc-500 hover:text-red-600"
                        [attr.aria-label]="'Delete ' + conversation.title"
                        (click)="remove(conversation)"
                      >
                        <svg viewBox="0 0 24 24" class="size-4" fill="none" stroke="currentColor" stroke-width="2">
                          <path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3" stroke-linejoin="round" />
                        </svg>
                      </button>
                    </div>
                  }
                </li>
              }
            </ul>
          </section>
        } @empty {
          <p class="px-3 text-sm text-zinc-500">No chats yet.</p>
        }
      </div>
      <button
        type="button"
        class="mt-2 flex items-center gap-2 rounded-lg px-3 py-2 text-sm hover:bg-zinc-200 dark:hover:bg-zinc-800"
        (click)="theme.toggle()"
      >
        {{ theme.theme() === 'dark' ? 'Light mode' : 'Dark mode' }}
      </button>
      <div class="mt-2 flex items-center gap-2 border-t border-zinc-200 px-3 pt-3 dark:border-zinc-800">
        <span class="min-w-0 flex-1 truncate text-sm text-zinc-500" [title]="auth.user()?.email ?? ''">
          {{ auth.user()?.email }}
        </span>
        <button
          type="button"
          class="rounded px-2 py-1 text-sm hover:bg-zinc-200 dark:hover:bg-zinc-800"
          (click)="logout()"
        >
          Log out
        </button>
      </div>
    </nav>
  `,
})
export class Sidebar {
  protected readonly store = inject(ChatStore);
  protected readonly theme = inject(ThemeService);
  protected readonly auth = inject(AuthService);

  protected async logout(): Promise<void> {
    try {
      await this.auth.logout();
    } catch {
      this.store.error.set('Could not log out. Check your connection and try again.');
      this.navigated.emit();
    }
  }
  protected readonly editingId = signal<string | null>(null);

  readonly navigated = output<void>();

  protected readonly groups = computed<Group[]>(() => {
    const now = new Date();
    const startOfToday = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
    const day = 24 * 60 * 60 * 1000;
    const groups: Group[] = [
      { label: 'Today', items: [] },
      { label: 'Yesterday', items: [] },
      { label: 'Previous 7 days', items: [] },
      { label: 'Older', items: [] },
    ];
    for (const conversation of this.store.conversations()) {
      const time = new Date(conversation.updatedAt).getTime();
      const index =
        time >= startOfToday ? 0 : time >= startOfToday - day ? 1 : time >= startOfToday - 7 * day ? 2 : 3;
      groups[index].items.push(conversation);
    }
    return groups.filter((g) => g.items.length > 0);
  });

  protected saveTitle(id: string, title: string): void {
    if (this.editingId() !== id) {
      return;
    }
    this.editingId.set(null);
    void this.store.rename(id, title);
  }

  protected remove(conversation: Conversation): void {
    if (confirm(`Delete "${conversation.title}"?`)) {
      void this.store.remove(conversation.id);
    }
  }
}
