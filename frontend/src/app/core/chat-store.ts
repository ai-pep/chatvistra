import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { AuthService } from './auth';
import { ChatApi, RequestRejectedError } from './chat-api';
import { ChatStreamEvent, Conversation, Message } from './models';

@Injectable({ providedIn: 'root' })
export class ChatStore {
  private readonly api = inject(ChatApi);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);
  private abortController: AbortController | null = null;
  /** Bumped on reset so responses requested for a previous user are dropped. */
  private generation = 0;

  readonly conversations = signal<Conversation[]>([]);
  readonly activeId = signal<string | null>(null);
  readonly messages = signal<Message[]>([]);
  readonly models = signal<string[]>([]);
  readonly selectedModel = signal('');
  readonly streaming = signal(false);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly activeConversation = computed(
    () => this.conversations().find((c) => c.id === this.activeId()) ?? null,
  );

  async init(): Promise<void> {
    const generation = this.generation;
    try {
      const [models, conversations] = await Promise.all([
        this.api.models(),
        this.api.conversations(),
      ]);
      if (generation !== this.generation) {
        return;
      }
      this.models.set(models.models);
      if (!this.selectedModel()) {
        this.selectedModel.set(models.defaultModel);
      }
      this.conversations.set(conversations);
    } catch {
      if (generation === this.generation) {
        this.error.set('Could not reach the server. Is the backend running?');
      }
    }
  }

  /** Forgets everything loaded for the previous user. */
  reset(): void {
    this.generation++;
    this.stop();
    this.conversations.set([]);
    this.activeId.set(null);
    this.messages.set([]);
    this.models.set([]);
    this.selectedModel.set('');
    this.error.set(null);
  }

  async open(id: string | null): Promise<void> {
    if (id === this.activeId()) {
      return;
    }
    this.stop();
    this.activeId.set(id);
    this.messages.set([]);
    this.error.set(null);
    if (!id) {
      return;
    }
    this.loading.set(true);
    try {
      const messages = await this.api.messages(id);
      if (this.activeId() !== id) {
        return;
      }
      this.messages.set(messages);
      const conversation = this.conversations().find((c) => c.id === id);
      if (conversation) {
        this.selectedModel.set(conversation.model);
      }
    } catch {
      if (this.activeId() === id) {
        this.error.set('Could not load this chat.');
      }
    } finally {
      this.loading.set(false);
    }
  }

  async send(text: string): Promise<void> {
    const content = text.trim();
    if (!content || this.streaming()) {
      return;
    }
    this.error.set(null);
    let id = this.activeId();
    if (!id) {
      try {
        const conversation = await this.api.createConversation(this.selectedModel());
        this.conversations.update((list) => [conversation, ...list]);
        this.activeId.set(conversation.id);
        id = conversation.id;
        void this.router.navigate(['/c', id]);
      } catch {
        this.error.set('Could not start a new chat.');
        return;
      }
    }
    this.messages.update((list) => [...list, { role: 'USER', content }]);
    await this.runStream(id, (signal) => this.api.sendMessage(id, content, signal), true);
  }

  async regenerate(): Promise<void> {
    const id = this.activeId();
    if (!id || this.streaming()) {
      return;
    }
    this.messages.update((list) =>
      list.at(-1)?.role === 'ASSISTANT' ? list.slice(0, -1) : list,
    );
    await this.runStream(id, (signal) => this.api.regenerate(id, signal));
  }

  stop(): void {
    this.abortController?.abort();
  }

  async selectModel(model: string): Promise<void> {
    this.selectedModel.set(model);
    const id = this.activeId();
    if (id) {
      const updated = await this.api.updateConversation(id, { model });
      this.replaceConversation(updated);
    }
  }

  async rename(id: string, title: string): Promise<void> {
    const trimmed = title.trim();
    if (!trimmed) {
      return;
    }
    this.replaceConversation(await this.api.updateConversation(id, { title: trimmed }));
  }

  async remove(id: string): Promise<void> {
    await this.api.deleteConversation(id);
    this.conversations.update((list) => list.filter((c) => c.id !== id));
    if (this.activeId() === id) {
      await this.open(null);
      void this.router.navigate(['/']);
    }
  }

  private async runStream(
    conversationId: string,
    start: (signal: AbortSignal) => AsyncGenerator<ChatStreamEvent>,
    removeMessageIfRejected = false,
  ): Promise<void> {
    const controller = new AbortController();
    this.abortController = controller;
    this.streaming.set(true);
    this.messages.update((list) => [...list, { role: 'ASSISTANT', content: '', pending: true }]);
    try {
      for await (const event of start(controller.signal)) {
        this.apply(conversationId, event);
      }
    } catch (e) {
      if (e instanceof RequestRejectedError && e.status === 401) {
        this.auth.expired();
      }
      if (removeMessageIfRejected && e instanceof RequestRejectedError) {
        this.messages.update((list) => list.slice(0, -2));
        this.error.set(
          e.status === 400
            ? 'Your message could not be sent. It may be too long.'
            : 'Your message could not be sent. Please try again.',
        );
      } else if (!controller.signal.aborted) {
        this.updateLastMessage({ error: 'Connection to the server was lost.' });
      }
    } finally {
      this.updateLastMessage({ pending: false });
      this.streaming.set(false);
      if (this.abortController === controller) {
        this.abortController = null;
      }
      this.touch(conversationId);
    }
  }

  private apply(conversationId: string, event: ChatStreamEvent): void {
    switch (event.type) {
      case 'token':
        this.updateLastMessage((m) => ({ content: m.content + event.content }));
        break;
      case 'done':
        this.updateLastMessage({ id: event.messageId, pending: false });
        break;
      case 'title': {
        const conversation = this.conversations().find((c) => c.id === conversationId);
        if (conversation) {
          this.replaceConversation({ ...conversation, title: event.title });
        }
        break;
      }
      case 'error':
        this.updateLastMessage({ error: event.error, pending: false });
        break;
    }
  }

  private updateLastMessage(changes: Partial<Message> | ((m: Message) => Partial<Message>)): void {
    this.messages.update((list) => {
      const last = list.at(-1);
      if (!last || last.role !== 'ASSISTANT') {
        return list;
      }
      const patch = typeof changes === 'function' ? changes(last) : changes;
      return [...list.slice(0, -1), { ...last, ...patch }];
    });
  }

  private replaceConversation(updated: Conversation): void {
    this.conversations.update((list) => list.map((c) => (c.id === updated.id ? updated : c)));
  }

  private touch(id: string): void {
    this.conversations.update((list) => {
      const conversation = list.find((c) => c.id === id);
      if (!conversation) {
        return list;
      }
      const touched = { ...conversation, updatedAt: new Date().toISOString() };
      return [touched, ...list.filter((c) => c.id !== id)];
    });
  }
}
