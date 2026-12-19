import { Component, computed, inject, input } from '@angular/core';
import { DomSanitizer } from '@angular/platform-browser';

import { renderMarkdown } from '../core/markdown';

@Component({
  selector: 'app-markdown-view',
  template: `<div
    class="prose prose-zinc max-w-none dark:prose-invert prose-pre:bg-zinc-950 prose-pre:text-zinc-100"
    [innerHTML]="html()"
    (click)="onClick($event)"
  ></div>`,
})
export class MarkdownView {
  private readonly sanitizer = inject(DomSanitizer);

  readonly content = input.required<string>();

  protected readonly html = computed(() =>
    this.sanitizer.bypassSecurityTrustHtml(renderMarkdown(this.content())),
  );

  protected onClick(event: MouseEvent): void {
    const button = (event.target as HTMLElement).closest<HTMLButtonElement>('.copy-btn');
    const code = button?.parentElement?.querySelector('pre')?.textContent;
    if (!button || code == null) {
      return;
    }
    void navigator.clipboard?.writeText(code).then(() => {
      button.textContent = 'Copied!';
      setTimeout(() => (button.textContent = 'Copy'), 1500);
    });
  }
}
