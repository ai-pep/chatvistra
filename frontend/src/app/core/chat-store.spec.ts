import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { AuthService } from './auth';
import { ChatApi, RequestRejectedError } from './chat-api';
import { ChatStore } from './chat-store';
import { ChatStreamEvent, Conversation } from './models';

const conversation: Conversation = {
  id: 'c1',
  title: 'New chat',
  model: 'gpt-4o-mini',
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
};

async function* events(...items: ChatStreamEvent[]): AsyncGenerator<ChatStreamEvent> {
  for (const item of items) {
    yield item;
  }
}

describe('ChatStore', () => {
  let store: ChatStore;
  let api: Record<string, ReturnType<typeof vi.fn>>;
  let auth: { expired: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    api = {
      models: vi.fn().mockResolvedValue({ defaultModel: 'gpt-4o-mini', models: ['gpt-4o-mini'] }),
      conversations: vi.fn().mockResolvedValue([]),
      createConversation: vi.fn().mockResolvedValue(conversation),
      messages: vi.fn().mockResolvedValue([]),
      sendMessage: vi.fn(),
      regenerate: vi.fn(),
    };
    auth = { expired: vi.fn() };
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: '**', children: [] }]),
        { provide: ChatApi, useValue: api },
        { provide: AuthService, useValue: auth },
      ],
    });
    store = TestBed.inject(ChatStore);
  });

  it('creates a chat and streams the answer into the last message', async () => {
    await store.init();
    api['sendMessage'].mockReturnValue(
      events(
        { type: 'token', content: 'Hello' },
        { type: 'token', content: ' world' },
        { type: 'done', messageId: 'm2' },
        { type: 'title', title: 'Greeting' },
      ),
    );

    await store.send('  Hi  ');

    expect(api['createConversation']).toHaveBeenCalledWith('gpt-4o-mini');
    expect(api['sendMessage']).toHaveBeenCalledWith('c1', 'Hi', expect.any(AbortSignal));
    expect(store.messages()).toEqual([
      { role: 'USER', content: 'Hi' },
      { role: 'ASSISTANT', content: 'Hello world', id: 'm2', pending: false },
    ]);
    expect(store.conversations()[0].title).toBe('Greeting');
    expect(store.streaming()).toBe(false);
  });

  it('shows server errors on the assistant message', async () => {
    api['sendMessage'].mockReturnValue(events({ type: 'error', error: 'Bad key' }));

    await store.send('Hi');

    expect(store.messages().at(-1)).toMatchObject({ role: 'ASSISTANT', error: 'Bad key' });
  });

  it('regenerate replaces the last answer', async () => {
    api['sendMessage'].mockReturnValue(events({ type: 'token', content: 'First' }));
    api['regenerate'].mockReturnValue(events({ type: 'token', content: 'Second' }));

    await store.send('Hi');
    await store.regenerate();

    expect(store.messages().map((m) => m.content)).toEqual(['Hi', 'Second']);
  });

  it('removes a message the server rejected instead of keeping it for retry', async () => {
    api['sendMessage'].mockImplementation(async function* () {
      throw new RequestRejectedError(400);
    });

    await store.send('Too long');

    expect(store.messages()).toEqual([]);
    expect(store.error()).toContain('could not be sent');
    expect(auth.expired).not.toHaveBeenCalled();
  });

  it('drops responses that arrive after a reset', async () => {
    let finish!: () => void;
    api['models'].mockReturnValue(
      new Promise((resolve) => (finish = () => resolve({ models: ['m'], defaultModel: 'm' }))),
    );
    api['conversations'].mockResolvedValue([{ id: 'old', title: 'Old user chat', model: 'm' }]);

    const loading = store.init();
    store.reset();
    finish();
    await loading;

    expect(store.conversations()).toEqual([]);
    expect(store.models()).toEqual([]);
  });

  it('sends the user to log in when the session has expired', async () => {
    api['sendMessage'].mockImplementation(async function* () {
      throw new RequestRejectedError(401);
    });

    await store.send('Hi');

    expect(auth.expired).toHaveBeenCalled();
  });
});
