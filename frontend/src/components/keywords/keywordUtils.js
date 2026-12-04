export function hasWildcardPattern(word) {
  if (!word) return false;
  const trimmed = word.trim();
  if (!trimmed.includes('*')) return false;
  return trimmed.replace(/[\s*]+/g, '').length > 0;
}

function escapeRegex(str) {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function escapeLiteralWithFlexibleSpaces(segment) {
  if (!segment) return '';
  return segment
    .split(/(\s+)/)
    .map((token) => (/^\s+$/.test(token) ? '\\s+' : escapeRegex(token)))
    .join('');
}

export function buildKeywordPatternString(word, isWildcard) {
  const trimmed = (word || '').trim();
  if (!trimmed) return null;

  if (isWildcard && hasWildcardPattern(trimmed)) {
    const normalized = trimmed.replace(/\*+/g, '*');
    const startsWithStar = normalized.startsWith('*');
    const endsWithStar = normalized.endsWith('*');
    const body = normalized
      .split('*')
      .map(escapeLiteralWithFlexibleSpaces)
      .join('[\\p{L}\\p{N}]*');

    const prefix = startsWithStar ? '(?<![\\p{L}\\p{N}])' : '(?<![\\p{L}\\p{N}_])';
    const suffix = endsWithStar ? '' : '(?![\\p{L}\\p{N}_])';
    return `${prefix}${body}${suffix}`;
  }

  return `(?<![\\p{L}\\p{N}_])${escapeLiteralWithFlexibleSpaces(trimmed)}(?![\\p{L}\\p{N}_])`;
}

export function buildKeywordRegex(word, isWildcard, flags = 'giu') {
  const patternStr = buildKeywordPatternString(word, isWildcard);
  if (!patternStr) return null;
  try {
    return new RegExp(patternStr, flags);
  } catch {
    return null;
  }
}

export function parseKeywordsString(raw) {
  if (!raw) return [];
  return raw
    .split(',')
    .map((part) => part.trim())
    .filter(Boolean)
    .map((item) => {
      let current = item;
      let isWildcard = false;

      if (current.toUpperCase().endsWith(':WILDCARD')) {
        isWildcard = true;
        current = current.substring(0, current.length - ':WILDCARD'.length).trim();
      }

      const idx = current.lastIndexOf(':');
      if (idx > 0) {
        const word = current.substring(0, idx).trim();
        const val = current.substring(idx + 1).trim().toUpperCase();
        const validWildcard = isWildcard && hasWildcardPattern(word);
        if (val === 'EXCLUDED') {
          return { word, score: 50, isExcluded: true, isWildcard: validWildcard };
        }
        const parsedScore = parseInt(val, 10);
        return {
          word,
          score: Number.isNaN(parsedScore) ? 50 : Math.max(1, Math.min(100, parsedScore)),
          isExcluded: false,
          isWildcard: validWildcard,
        };
      }
      return {
        word: current,
        score: 50,
        isExcluded: false,
        isWildcard: isWildcard && hasWildcardPattern(current),
      };
    });
}

export function serializeKeywordsList(list) {
  return list
    .map((k) => {
      const cleanWord = k.word.trim();
      const validWildcard = Boolean(k.isWildcard && hasWildcardPattern(cleanWord));
      return `${cleanWord}:${k.isExcluded ? 'EXCLUDED' : k.score}${
        validWildcard ? ':WILDCARD' : ''
      }`;
    })
    .join(', ');
}
