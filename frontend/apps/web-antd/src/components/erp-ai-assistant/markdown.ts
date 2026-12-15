import { MarkdownIt } from '@vben/plugins/markmap';

const md = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true,
});

const defaultLinkOpen =
  md.renderer.rules.link_open ??
  ((tokens, idx, options, _env, self) =>
    self.renderToken(tokens, idx, options));

md.renderer.rules.link_open = (tokens, idx, options, env, self) => {
  const token = tokens[idx];
  if (token) {
    token.attrSet('target', '_blank');
    token.attrSet('rel', 'noopener noreferrer');
  }
  return defaultLinkOpen(tokens, idx, options, env, self);
};

md.renderer.rules.fence = (tokens, idx) => {
  const token = tokens[idx];
  const lang = md.utils.escapeHtml((token?.info || '').trim().split(/\s+/)[0] || '');
  const code = md.utils.escapeHtml(token?.content || '');
  return `<div class="ai-code-wrap"><div class="ai-code-head"><span>${lang || 'text'}</span><button type="button" class="ai-code-copy-btn">复制</button></div><pre><code>${code}</code></pre></div>`;
};

/**
 * 将助手回复渲染为紧凑侧栏 HTML（配合 v-dompurify-html 做 XSS 净化）
 */
export function renderAssistantMarkdown(src?: string): string {
  const text = String(src || '');
  if (!text.trim()) {
    return '';
  }
  return md.render(text);
}
