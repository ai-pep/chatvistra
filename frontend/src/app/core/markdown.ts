import DOMPurify from 'dompurify';
import hljs from 'highlight.js/lib/common';
import { Marked } from 'marked';
import { markedHighlight } from 'marked-highlight';

const marked = new Marked(
  markedHighlight({
    emptyLangClass: 'hljs',
    langPrefix: 'hljs language-',
    highlight(code, lang) {
      const language = hljs.getLanguage(lang) ? lang : 'plaintext';
      return hljs.highlight(code, { language }).value;
    },
  }),
  { gfm: true, breaks: true },
);

/** Converts Markdown to sanitized HTML; code blocks get a copy button. */
export function renderMarkdown(markdown: string): string {
  const html = marked.parse(markdown, { async: false });
  const withCopyButtons = html
    .replaceAll('<pre>', '<div class="code-block"><button type="button" class="copy-btn">Copy</button><pre>')
    .replaceAll('</pre>', '</pre></div>');
  return DOMPurify.sanitize(withCopyButtons);
}
