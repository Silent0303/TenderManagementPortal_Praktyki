import { Fragment } from 'react';

function renderInline(text, onOpenTenderId) {
  if (!text) return null;
  const tokenRegex = /(\[#\d+\]|\*\*[^*]+\*\*|`[^`]+`)/g;
  const parts = text.split(tokenRegex);

  return parts.map((part, idx) => {
    if (!part) return null;

    const idMatch = part.match(/^\[#(\d+)\]$/);
    if (idMatch) {
      const tid = Number(idMatch[1]);
      return (
        <button
          key={idx}
          type="button"
          onClick={() => onOpenTenderId && onOpenTenderId(tid)}
          title={`Otwórz szczegóły przetargu #${tid}`}
          className="inline-flex items-center px-1.5 py-0.5 mx-0.5 rounded bg-blue-100 hover:bg-blue-200 border border-blue-500 font-mono text-xs font-extrabold text-blue-900 cursor-pointer align-baseline transition"
        >
          #{tid}
        </button>
      );
    }

    if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
      return (
        <strong key={idx} className="font-extrabold text-black">
          {renderInline(part.slice(2, -2), onOpenTenderId)}
        </strong>
      );
    }

    if (part.startsWith('`') && part.endsWith('`') && part.length > 2) {
      return (
        <code
          key={idx}
          className="px-1.5 py-0.5 rounded bg-slate-100 border border-slate-300 font-mono text-xs text-black"
        >
          {part.slice(1, -1)}
        </code>
      );
    }

    return <Fragment key={idx}>{part}</Fragment>;
  });
}

export default function AiMarkdownResult({ markdown, onOpenTenderId }) {
  if (!markdown) {
    return (
      <div className="text-xs font-semibold text-slate-600">
        Brak treści analizy do wyświetlenia.
      </div>
    );
  }

  const lines = markdown.replace(/\r\n/g, '\n').split('\n');
  const blocks = [];
  let currentList = null;

  const flushList = () => {
    if (currentList) {
      blocks.push(currentList);
      currentList = null;
    }
  };

  for (let i = 0; i < lines.length; i++) {
    const raw = lines[i];
    const trimmed = raw.trim();

    if (!trimmed) {
      flushList();
      continue;
    }

    if (trimmed.startsWith('### ')) {
      flushList();
      blocks.push({ type: 'h3', text: trimmed.slice(4).trim() });
      continue;
    }
    if (trimmed.startsWith('## ')) {
      flushList();
      blocks.push({ type: 'h2', text: trimmed.slice(3).trim() });
      continue;
    }
    if (trimmed.startsWith('# ')) {
      flushList();
      blocks.push({ type: 'h1', text: trimmed.slice(2).trim() });
      continue;
    }
    if (/^---+$/.test(trimmed)) {
      flushList();
      blocks.push({ type: 'hr' });
      continue;
    }

    const ulMatch = trimmed.match(/^[-*•]\s+(.*)$/);
    if (ulMatch) {
      if (!currentList || currentList.type !== 'ul') {
        flushList();
        currentList = { type: 'ul', items: [] };
      }
      currentList.items.push(ulMatch[1]);
      continue;
    }

    const olMatch = trimmed.match(/^\d+[.)]\s+(.*)$/);
    if (olMatch) {
      if (!currentList || currentList.type !== 'ol') {
        flushList();
        currentList = { type: 'ol', items: [] };
      }
      currentList.items.push(olMatch[1]);
      continue;
    }

    flushList();
    blocks.push({ type: 'p', text: trimmed });
  }
  flushList();

  return (
    <div className="space-y-3 text-sm leading-relaxed text-black">
      {blocks.map((block, idx) => {
        if (block.type === 'h1') {
          return (
            <h3 key={idx} className="text-lg font-extrabold text-black pt-2 border-b border-blue-200 pb-1">
              {renderInline(block.text, onOpenTenderId)}
            </h3>
          );
        }
        if (block.type === 'h2') {
          return (
            <h4 key={idx} className="text-base font-extrabold text-black pt-2">
              {renderInline(block.text, onOpenTenderId)}
            </h4>
          );
        }
        if (block.type === 'h3') {
          return (
            <h5 key={idx} className="text-sm font-extrabold text-blue-900 pt-1">
              {renderInline(block.text, onOpenTenderId)}
            </h5>
          );
        }
        if (block.type === 'hr') {
          return <hr key={idx} className="border-blue-200 my-2" />;
        }
        if (block.type === 'ul') {
          return (
            <ul key={idx} className="list-disc pl-5 space-y-1.5">
              {block.items.map((item, i) => (
                <li key={i} className="font-medium">
                  {renderInline(item, onOpenTenderId)}
                </li>
              ))}
            </ul>
          );
        }
        if (block.type === 'ol') {
          return (
            <ol key={idx} className="list-decimal pl-5 space-y-1.5">
              {block.items.map((item, i) => (
                <li key={i} className="font-medium">
                  {renderInline(item, onOpenTenderId)}
                </li>
              ))}
            </ol>
          );
        }
        return (
          <p key={idx} className="font-medium whitespace-pre-wrap">
            {renderInline(block.text, onOpenTenderId)}
          </p>
        );
      })}
    </div>
  );
}
