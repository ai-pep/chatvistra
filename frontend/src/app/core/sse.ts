import { ChatStreamEvent } from './models';

/** Reads a `text/event-stream` body and yields the parsed chat events. */
export async function* readChatEvents(
  body: ReadableStream<Uint8Array>,
): AsyncGenerator<ChatStreamEvent> {
  const reader = body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  while (true) {
    const { value, done } = await reader.read();
    if (done) {
      break;
    }
    buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n');
    let boundary: number;
    while ((boundary = buffer.indexOf('\n\n')) >= 0) {
      const event = parseEvent(buffer.slice(0, boundary));
      buffer = buffer.slice(boundary + 2);
      if (event) {
        yield event;
      }
    }
  }
  const last = parseEvent(buffer);
  if (last) {
    yield last;
  }
}

export function parseEvent(block: string): ChatStreamEvent | null {
  let name = 'message';
  const data: string[] = [];
  for (const line of block.split('\n')) {
    if (line.startsWith('event:')) {
      name = line.slice(6).trim();
    } else if (line.startsWith('data:')) {
      data.push(line.slice(5).replace(/^ /, ''));
    }
  }
  if (data.length === 0) {
    return null;
  }
  const payload = JSON.parse(data.join('\n'));
  switch (name) {
    case 'token':
      return { type: 'token', content: payload.content ?? '' };
    case 'done':
      return { type: 'done', messageId: payload.messageId };
    case 'title':
      return { type: 'title', title: payload.title };
    case 'error':
      return { type: 'error', error: payload.error };
    default:
      return null;
  }
}
