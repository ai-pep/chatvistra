import { parseEvent, readChatEvents } from './sse';

function streamOf(...chunks: string[]): ReadableStream<Uint8Array> {
  const encoder = new TextEncoder();
  return new ReadableStream({
    start(controller) {
      chunks.forEach((chunk) => controller.enqueue(encoder.encode(chunk)));
      controller.close();
    },
  });
}

describe('sse', () => {
  it('parses named events with JSON data', () => {
    expect(parseEvent('event:token\ndata:{"content":" hi"}')).toEqual({
      type: 'token',
      content: ' hi',
    });
    expect(parseEvent('event:error\ndata:{"error":"boom"}')).toEqual({
      type: 'error',
      error: 'boom',
    });
    expect(parseEvent(': comment')).toBeNull();
  });

  it('reads events split across chunks', async () => {
    const events = [];
    for await (const event of readChatEvents(
      streamOf(
        'event:token\ndata:{"content":"Hel',
        'lo"}\n\nevent:token\ndata:{"content":"\\n```"}\n\n',
        'event:done\ndata:{"messageId":"m1"}\n\nevent:title\ndata:{"title":"Greeting"}\n\n',
      ),
    )) {
      events.push(event);
    }
    expect(events).toEqual([
      { type: 'token', content: 'Hello' },
      { type: 'token', content: '\n```' },
      { type: 'done', messageId: 'm1' },
      { type: 'title', title: 'Greeting' },
    ]);
  });
});
