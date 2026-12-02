function escapeMdCell(value) {
  return String(value ?? '').replace(/\|/g, '\\|').replace(/\r?\n/g, ' ').trim();
}

function formatDateIsoDate(iso) {
  const d = iso ? new Date(iso) : new Date();
  if (Number.isNaN(d.getTime())) {
    return new Date().toISOString().slice(0, 10);
  }
  const yyyy = d.getFullYear();
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  return `${yyyy}-${mm}-${dd}`;
}

function formatPlDateTime(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? String(iso) : d.toLocaleString('pl-PL');
}

function formatTokensLine(usage) {
  if (!usage) return null;
  const parts = [];
  if (usage.inputTokens != null) parts.push(`Wejście: ${Number(usage.inputTokens).toLocaleString('pl-PL')}`);
  if (usage.outputTokens != null) parts.push(`Wyjście: ${Number(usage.outputTokens).toLocaleString('pl-PL')}`);
  if (Number(usage.thinkingTokens) > 0) parts.push(`Myślenie: ${Number(usage.thinkingTokens).toLocaleString('pl-PL')}`);
  if (Number(usage.cachedTokens) > 0) parts.push(`Cache: ${Number(usage.cachedTokens).toLocaleString('pl-PL')}`);
  if (usage.totalTokens != null) parts.push(`Razem: ${Number(usage.totalTokens).toLocaleString('pl-PL')}`);
  return parts.length > 0 ? parts.join(' | ') : null;
}

export function buildAnalysisMarkdown(analysis) {
  if (!analysis) return '';

  const isAudit = analysis.mode === 'ENDPOINT_AUDIT';
  const modeLabel = isAudit ? 'Audyt endpointów' : 'Analiza przetargów';
  const seqLabel = analysis.fetchRunSeqNo != null
    ? `#${analysis.fetchRunSeqNo}`
    : analysis.fetchRunId != null
    ? `#${analysis.fetchRunId}`
    : '—';

  const lines = [];
  lines.push(`# ${modeLabel} — Raport ${seqLabel}`);
  lines.push('');
  lines.push(`- **Tryb:** ${modeLabel}`);
  lines.push(`- **Raport:** ${analysis.fetchRunLabel || seqLabel}`);
  lines.push(`- **Data wykonania:** ${formatPlDateTime(analysis.createdAt)}`);
  lines.push(`- **Model AI:** \`${analysis.modelName || '—'}\`${analysis.aiConfigName ? ` (${analysis.aiConfigName})` : ''}`);
  lines.push(`- **Przeanalizowanych przetargów:** ${analysis.analyzedTendersCount ?? 0}`);

  const tokensLine = formatTokensLine(analysis.usage);
  if (tokensLine) {
    lines.push(`- **Zużycie tokenów:** ${tokensLine}`);
  }
  if (Array.isArray(analysis.autoObservedIds) && analysis.autoObservedIds.length > 0) {
    lines.push(
      `- **Dodano automatycznie do obserwowanych:** ${analysis.autoObservedIds
        .map((id) => `#${id}`)
        .join(', ')}`
    );
  }

  lines.push('');
  lines.push('## Zapytanie');
  lines.push('');
  lines.push(analysis.userPrompt || '—');

  lines.push('');
  lines.push('## Wynik analizy');
  lines.push('');
  lines.push((analysis.resultMarkdown || '').trim() || 'Brak treści analizy.');

  if (Array.isArray(analysis.endpointStats) && analysis.endpointStats.length > 0) {
    lines.push('');
    lines.push('## Statystyki jakości źródeł');
    lines.push('');
    lines.push(
      '| Źródło / Endpoint | Przetargi | Brak terminu | Brak zamawiającego | Krótki/brak opisu | Śr. długość opisu | Duplikaty tytułów | Jakość |'
    );
    lines.push('|---|---:|---:|---:|---:|---:|---:|---:|');
    for (const st of analysis.endpointStats) {
      lines.push(
        `| ${escapeMdCell(st.source)} | ${st.tendersCount} | ${st.missingDeadlinePct}% | ${st.missingOrganizationPct}% | ${st.missingDescriptionPct}% | ${st.avgDescriptionLength} zn. | ${st.duplicateTitlesCount} | ${st.qualityScore}/100 |`
      );
    }
  }

  if (Array.isArray(analysis.endpointFindings) && analysis.endpointFindings.length > 0) {
    lines.push('');
    lines.push('### Wnioski AI per endpoint');
    lines.push('');
    for (const f of analysis.endpointFindings) {
      lines.push(`- **[${f.severity || 'INFO'}] ${f.source}:** ${f.finding}`);
    }
  }

  if (Array.isArray(analysis.recommendations) && analysis.recommendations.length > 0) {
    lines.push('');
    lines.push('## Rekomendowane przetargi');
    lines.push('');
    for (const rec of analysis.recommendations) {
      const isChecked = rec.currentStatus === 'INTERESTED' || rec.autoObserved;
      const mark = isChecked ? 'x' : ' ';
      const extPart = rec.externalId ? ` (${rec.externalId})` : '';
      const statusSuffix = rec.autoObserved
        ? ' — *dodano automatycznie*'
        : rec.currentStatus === 'INTERESTED'
        ? ' — *obserwowane*'
        : '';
      const linkPart = rec.sourceUrl ? ` — [Link źródłowy](${rec.sourceUrl})` : '';
      lines.push(
        `- [${mark}] **[#${rec.tenderId}]${extPart} ${rec.title || ''}** — Pewność: \`${rec.confidence || 'MEDIUM'}\`${statusSuffix}${linkPart}`
      );
      if (rec.reason) {
        lines.push(`  - Uzasadnienie: ${rec.reason}`);
      }
    }
  }

  lines.push('');
  return lines.join('\n');
}

export function downloadAnalysisMarkdown(analysis) {
  if (!analysis) return;
  const content = buildAnalysisMarkdown(analysis);
  const seqPart = analysis.fetchRunSeqNo ?? analysis.fetchRunId ?? analysis.id ?? 'x';
  const datePart = formatDateIsoDate(analysis.createdAt);
  const prefix = analysis.mode === 'ENDPOINT_AUDIT' ? 'audyt-ai' : 'analiza-ai';
  const filename = `${prefix}-raport-${seqPart}-${datePart}.md`;

  const blob = new Blob([content], { type: 'text/markdown;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}
