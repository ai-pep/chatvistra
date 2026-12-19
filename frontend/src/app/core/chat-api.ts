import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { ChatStreamEvent, Conversation, Message, ModelsResponse } from './models';
import { readChatEvents } from './sse';

const API = '/api';

@Injectable({ providedIn: 'root' })
export class ChatApi {
  private readonly http = inject(HttpClient);

  models(): Promise<ModelsResponse> {
    return firstValueFrom(this.http.get<ModelsResponse>(`${API}/models`));
  }

  conversations(): Promise<Conversation[]> {
    return firstValueFrom(this.http.get<Conversation[]>(`${API}/conversations`));
  }

  createConversation(model: string): Promise<Conversation> {
    return firstValueFrom(this.http.post<Conversation>(`${API}/conversations`, { model }));
  }

  updateConversation(id: string, changes: { title?: string; model?: string }): Promise<Conversation> {
    return firstValueFrom(this.http.patch<Conversation>(`${API}/conversations/${id}`, changes));
  }

  deleteConversation(id: string): Promise<void> {
    return firstValueFrom(this.http.delete<void>(`${API}/conversations/${id}`));
  }

  messages(id: string): Promise<Message[]> {
    return firstValueFrom(this.http.get<Message[]>(`${API}/conversations/${id}/messages`));
  }

  sendMessage(id: string, content: string, signal: AbortSignal): AsyncGenerator<ChatStreamEvent> {
    return this.stream(`${API}/conversations/${id}/messages`, { content }, signal);
  }

  regenerate(id: string, signal: AbortSignal): AsyncGenerator<ChatStreamEvent> {
    return this.stream(`${API}/conversations/${id}/regenerate`, undefined, signal);
  }

  private async *stream(
    url: string,
    body: unknown,
    signal: AbortSignal,
  ): AsyncGenerator<ChatStreamEvent> {
    const response = await fetch(url, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
        'X-XSRF-TOKEN': xsrfToken(),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    });
    if (!response.ok || !response.body) {
      throw new RequestRejectedError(response.status);
    }
    yield* readChatEvents(response.body);
  }
}

function xsrfToken(): string {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]*)/);
  return match ? decodeURIComponent(match[1]) : '';
}

/** The server refused the request before any answer was streamed. */
export class RequestRejectedError extends Error {
  constructor(readonly status: number) {
    super(`Request failed with status ${status}`);
  }
}
