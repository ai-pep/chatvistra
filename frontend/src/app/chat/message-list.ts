import { Component, ElementRef, effect, inject, output, signal, viewChild } from '@angular/core';

import { ChatStore } from '../core/chat-store';
import { MarkdownView } from './markdown-view';

const SUGGESTIONS = [
  'Explain Angular signals with a simple example',
  'Write a Java 21 record for a REST API response',
  'Give me 5 ideas for a weekend side project',
  'Summarize the difference between SQL and NoSQL',
];

@Component({
  selector: 'app-message-list',
  imports: [MarkdownView],
  host: { class: 'block h-full overflow-y-auto' },
  template: `
    <div #scroller class="h-full overflow-y-auto">
      @if (store.messages().length === 0 && !store.loading()) {
        <div class="mx-auto flex h-full max-w-3xl flex-col items-center justify-center px-4 text-center">
          <h1 class="mb-2 text-3xl font-semibold">How can I help you today?</h1>
          <p class="mb-8 text-zinc-500 dark:text-zinc-400">Ask anything. Answers stream in as they are written.</p>
          <div class="grid w-full gap-3 sm:grid-cols-2">
            @for (suggestion of suggestions; track suggestion) {
              <button
                type="button"
                class="rounded-xl border border-zinc-200 p-4 text-left text-sm hover:bg-zinc-50 dark:border-zinc-700 dark:hover:bg-zinc-800"
                (click)="suggest.emit(suggestion)"
              >
                {{ suggestion }}
              </button>
            }
          </div>
        </div>
      } @else {
        <div class="mx-auto max-w-3xl space-y-6 px-4 py-6">
          @for (message of store.messages(); track $index; let last = $last) {
            @if (message.role === 'USER') {
              <div class="flex justify-end">
                <div
                  class="max-w-[85%] rounded-3xl bg-zinc-100 px-5 py-2.5 whitespace-pre-wrap dark:bg-zinc-800"
                  data-testid="user-message"
                >{{ message.content }}</div>
              </div>
            } @else {
              <div class="group flex gap-4" data-testid="assistant-message">
                <div
                  class="flex size-8 shrink-0 items-center justify-center rounded-full bg-emerald-600 text-sm font-bold text-white"
                >
                  AI
                </div>
                <div class="min-w-0 flex-1">
                  @if (message.content) {
                    <app-markdown-view [content]="message.content" />
                  } @else if (message.pending) {
                    <div class="flex gap-1 py-3" aria-label="Thinking">
                      <span class="size-2 animate-bounce rounded-full bg-zinc-400"></span>
                      <span class="size-2 animate-bounce rounded-full bg-zinc-400 [animation-delay:150ms]"></span>
                      <span class="size-2 animate-bounce rounded-full bg-zinc-400 [animation-delay:300ms]"></span>
                    </div>
                  }
                  @if (message.error) {
                    <div
                      class="mt-2 rounded-lg border border-red-300 bg-red-50 px-3 py-2 text-sm text-red-700 dark:border-red-800 dark:bg-red-950 dark:text-red-300"
                      role="alert"
                    >
                      {{ message.error }}
                    </div>
                  }
                  @if (!message.pending) {
                    <div class="mt-2 flex gap-2 text-xs text-zinc-500">
                      @if (message.content) {
                        <button type="button" class="rounded px-2 py-1 hover:bg-zinc-100 dark:hover:bg-zinc-800" (click)="copy($index, message.content)">
                          {{ copiedIndex() === $index ? 'Copied!' : 'Copy' }}
                        </button>
                      }
                      @if (last && !store.streaming()) {
                        <button type="button" class="rounded px-2 py-1 hover:bg-zinc-100 dark:hover:bg-zinc-800" (click)="store.regenerate()">
                          {{ message.error ? 'Retry' : 'Regenerate' }}
                        </button>
                      }
                    </div>
                  }
                </div>
              </div>
            }
          }
          @if (store.messages().at(-1)?.role === 'USER' && !store.streaming()) {
            <div class="flex items-center gap-3 pl-12 text-sm text-zinc-500" data-testid="unanswered">
              No answer was saved for this message.
              <button type="button" class="rounded px-2 py-1 hover:bg-zinc-100 dark:hover:bg-zinc-800" (click)="store.regenerate()">
                Retry
              </button>
            </div>
          }
        </div>
      }
    </div>
  `,
})
export class MessageList {
  protected readonly store = inject(ChatStore);
  protected readonly suggestions = SUGGESTIONS;
  protected readonly copiedIndex = signal<number | null>(null);
  private readonly scroller = viewChild<ElementRef<HTMLElement>>('scroller');

  readonly suggest = output<string>();

  constructor() {
    effect(() => {
      const messages = this.store.messages();
      const element = this.scroller()?.nativeElement;
      if (element && messages.length) {
        queueMicrotask(() => element.scrollTo({ top: element.scrollHeight }));
      }
    });
  }

  protected copy(index: number, content: string): void {
    void navigator.clipboard?.writeText(content).then(() => {
      this.copiedIndex.set(index);
      setTimeout(() => this.copiedIndex.set(null), 1500);
    });
  }
}
