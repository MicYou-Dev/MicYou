function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function safeEscapedUrl(escapedRaw: string): string {
  const trimmed = escapedRaw.trim();
  if (/^https?:\/\/[^\s"'<>]+$/i.test(trimmed)) {
    return trimmed;
  }
  return '#';
}

/**
 * Renders untrusted Markdown (e.g. remote plugin READMEs) to safe HTML.
 * Raw HTML is escaped before Markdown expansion so arbitrary tags, event
 * handlers, or entity-encoded URL schemes can never be injected.
 */
export function renderSafeMarkdown(md: string): string {
  const codeBlocks: string[] = [];
  const inlineCodes: string[] = [];

  let html = md.replace(/```[^\n]*\n?[\s\S]*?```/g, (block) => {
    const code = block.replace(/```[^\n]*\n?/, '').replace(/\n?```\s*$/, '');
    codeBlocks.push(escapeHtml(code));
    return `\u0000CB${codeBlocks.length - 1}\u0000`;
  });

  html = html.replace(/`([^`\n]+)`/g, (_, code: string) => {
    inlineCodes.push(escapeHtml(code));
    return `\u0000IC${inlineCodes.length - 1}\u0000`;
  });

  // Escape all remaining text up front so raw HTML cannot survive or be crafted via Markdown.
  html = escapeHtml(html);

  html = html.replace(/^######\s+(.+)$/gm, '<h6 class="text-sm font-bold mt-5 mb-2 text-on-surface">$1</h6>');
  html = html.replace(/^#####\s+(.+)$/gm, '<h5 class="text-base font-bold mt-5 mb-2 text-on-surface">$1</h5>');
  html = html.replace(/^####\s+(.+)$/gm, '<h4 class="text-lg font-bold mt-5 mb-2 text-on-surface">$1</h4>');
  html = html.replace(/^###\s+(.+)$/gm, '<h3 class="text-xl font-bold mt-5 mb-2 text-on-surface border-b border-outline-variant/40 pb-1">$1</h3>');
  html = html.replace(/^##\s+(.+)$/gm, '<h2 class="text-2xl font-bold mt-6 mb-3 text-on-surface border-b border-outline-variant/40 pb-1">$1</h2>');
  html = html.replace(/^#\s+(.+)$/gm, '<h1 class="text-3xl font-bold mt-6 mb-4 text-on-surface">$1</h1>');

  html = html.replace(/\*\*\*([^*]+?)\*\*\*/g, '<strong><em>$1</em></strong>');
  html = html.replace(/\*\*([^*]+?)\*\*/g, '<strong class="font-semibold text-on-surface">$1</strong>');
  html = html.replace(/(^|[^*])\*([^*\n]+?)\*(?!\*)/g, '$1<em>$2</em>');

  html = html.replace(/!\[([^\]]*)\]\(([^)\s]+)[^)]*\)/g, (_, alt: string, url: string) => {
    const cleanUrl = safeEscapedUrl(url);
    if (cleanUrl === '#') return '';
    return `<img src="${cleanUrl}" alt="${alt}" class="max-w-full rounded-xl my-3 border border-outline-variant/40" loading="lazy" />`;
  });
  html = html.replace(/\[([^\]]+)\]\(([^)\s]+)[^)]*\)/g, (_, text: string, url: string) => {
    const cleanUrl = safeEscapedUrl(url);
    return `<a href="${cleanUrl}" data-external-href="${cleanUrl}" rel="noopener noreferrer" class="text-primary underline hover:text-primary/80 break-all">${text}</a>`;
  });

  html = html.replace(/^&gt;\s?(.+)$/gm, '<blockquote class="border-l-4 border-primary/60 pl-4 italic text-on-surface-variant my-3 bg-primary/8 py-2 pr-3 rounded-r-lg">$1</blockquote>');
  html = html.replace(/^\s*[-*]\s+(.+)$/gm, '<li class="ml-5 list-disc my-1 text-on-surface">$1</li>');
  html = html.replace(/^\s*\d+\.\s+(.+)$/gm, '<li class="ml-5 list-decimal my-1 text-on-surface">$1</li>');
  html = html.replace(/^(-{3,}|\*{3,}|_{3,})$/gm, '<hr class="my-5 border-outline-variant/40" />');

  const blocks = html.split(/\n{2,}/);
  html = blocks
    .map((block) => {
      block = block.trim();
      if (!block) return '';
      if (/^\u0000CB\d+\u0000$/.test(block)) return block;
      if (/^<(h[1-6]|ul|ol|li|pre|blockquote|img|hr|p)/i.test(block)) return block;
      return `<p class="my-3 text-sm text-on-surface leading-relaxed">${block.replace(/\n/g, '<br>')}</p>`;
    })
    .join('\n');

  html = html.replace(/(<li[\s\S]*?<\/li>\s*)+/g, (match) => `<ul class="my-3 space-y-1.5">${match}</ul>`);

  html = html.replace(
    /\u0000CB(\d+)\u0000/g,
    (_, i: string) =>
      `<pre class="bg-surface-container-high p-4 rounded-xl my-4 overflow-x-auto text-xs text-on-surface font-mono border border-outline-variant/50 select-text"><code>${codeBlocks[Number(i)]}</code></pre>`,
  );
  html = html.replace(
    /\u0000IC(\d+)\u0000/g,
    (_, i: string) =>
      `<code class="bg-surface-container-high px-1.5 py-0.5 rounded text-xs text-primary font-mono select-text">${inlineCodes[Number(i)]}</code>`,
  );
  return html;
}
