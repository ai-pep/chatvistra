export type Role = 'USER' | 'ASSISTANT';

export interface Conversation {
  id: string;
  title: string;
  model: string;
  createdAt: string;
  updatedAt: string;
}

export interface Message {
  id?: string;
  role: Role;
  content: string;
  createdAt?: string;
  pending?: boolean;
  error?: string;
}

export interface ModelsResponse {
  defaultModel: string;
  models: string[];
}

export type ChatStreamEvent =
  | { type: 'token'; content: string }
  | { type: 'done'; messageId: string }
  | { type: 'title'; title: string }
  | { type: 'error'; error: string };
