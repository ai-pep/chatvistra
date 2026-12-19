import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';

import { ChatStore } from '../core/chat-store';

@Component({
  selector: 'app-composer',
  template: `
    <form class="mx-auto w-full max-w-3xl px-4 pb-4" (submit)="$event.preventDefault(); submit()">
      <div
        class="flex items-end gap-2 rounded-3xl border border-zinc-300 bg-white p-2 pl-4 shadow-sm focus-within:border-zinc-400 dark:border-zinc-700 dark:bg-zinc-800"
      >
        <textarea
          #input
          rows="1"
          class="max-h-52 flex-1 resize-none bg-transparent py-2 outline-none placeholder:text-zinc-400"
          placeholder="Message Chatvistra"
          aria-label="Message"
          maxlength="20000"
          [value]="text()"
          (input)="onInput($event)"
          (keydown.enter)="onEnter($event)"
        ></textarea>
        @if (store.streaming()) {
          <button
            type="button"
            class="flex size-9 items-center justify-center rounded-full bg-zinc-900 text-white dark:bg-white dark:text-zinc-900"
            aria-label="Stop generating"
            (click)="store.stop()"
          >
            <span class="size-3 rounded-sm bg-current"></span>
          </button>
        } @else {
          <button
            type="submit"
            class="flex size-9 items-center justify-center rounded-full bg-zinc-900 text-white disabled:opacity-30 dark:bg-white dark:text-zinc-900"
            aria-label="Send message"
            [disabled]="!text().trim()"
          >
            <svg viewBox="0 0 24 24" class="size-5" fill="none" stroke="currentColor" stroke-width="2.5">
              <path d="M12 19V5M5 12l7-7 7 7" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </button>
        }
      </div>
      <p class="mt-2 text-center text-xs text-zinc-500">
        Chatvistra can make mistakes. Check important info.
      </p>
    </form>
  `,
})
export class Composer {
  protected readonly store = inject(ChatStore);
  protected readonly text = signal('');
  private readonly input = viewChild.required<ElementRef<HTMLTextAreaElement>>('input');

  focus(): void {
    this.input().nativeElement.focus();
  }

  setText(value: string): void {
    this.text.set(value);
    queueMicrotask(() => this.resize());
  }

  protected onInput(event: Event): void {
    this.text.set((event.target as HTMLTextAreaElement).value);
    this.resize();
  }

  protected onEnter(event: Event): void {
    const keyboardEvent = event as KeyboardEvent;
    if (keyboardEvent.shiftKey || keyboardEvent.isComposing) {
      return;
    }
    event.preventDefault();
    this.submit();
  }

  protected submit(): void {
    const value = this.text();
    if (!value.trim() || this.store.streaming()) {
      return;
    }
    this.setText('');
    void this.store.send(value);
  }

  private resize(): void {
    const element = this.input().nativeElement;
    element.style.height = 'auto';
    element.style.height = `${element.scrollHeight}px`;
  }
}
