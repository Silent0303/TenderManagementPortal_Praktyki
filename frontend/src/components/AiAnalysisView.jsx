import { useState, useEffect, useMemo, useCallback } from 'react';
import {
  Sparkles,
  Play,
  Loader2,
  BookmarkCheck,
  Database,
  History,
  Trash2,
  AlertCircle,
  CheckCircle2,
  RefreshCw,
  SlidersHorizontal,
  ShieldCheck,
  Eye,
  X,
  FileSearch,
  BarChart3,
  Download,
  Gauge,
} from 'lucide-react';
import ConfirmModal from './ConfirmModal';
import TenderDetailsModal from './tenders/TenderDetailsModal';
import AiMarkdownResult from './ai/AiMarkdownResult';
import { downloadAnalysisMarkdown } from './ai/aiMarkdownExport';
import {
  deleteAiAnalysis,
  getAiAnalysis,
  getAiUsageStatus,
  getTenderForAnalysis,
  listAiAnalyses,
  observeFromAiAnalysis,
  previewRunForAi,
  runAiAnalysis,
} from '../services/aiAnalysisApi';
import { getRuns } from '../services/automationApi';
import { fetchAiModels, getAiConfigs } from '../services/aiApi';
import { getKeywordCategories } from '../services/keywordsApi';
import { updateTenderStatus } from '../services/tendersApi';
import { RESOURCE_TYPES } from '../rolesStore';
import { useAccessibleResources } from '../hooks/useAccessibleResources';
import { useConfirmDialog } from '../hooks/useConfirmDialog';
import { useNowTick } from '../hooks/usePolling';
import { formatDateTimePl } from './tenders/tenderUtils';

const PRESETS_BY_MODE = {
  TENDER_ANALYSIS: [
    {
      label: 'TOP 5 najbardziej trafnych do obserwowania',
      prompt:
        'Wybierz TOP 5 najbardziej trafnych i wartościowych biznesowo przetargów z tego raportu. Uzasadnij każdy wybór (zakres, termin, dopasowanie) i wskaż je do obserwowania.',
    },
    {
      label: 'Wyłap szum i fałszywe trafienia',
      prompt:
        'Zidentyfikuj szum oraz fałszywe trafienia (przetargi niepasujące merytorycznie mimo dopasowania słów kluczowych). Wypisz je wraz z przyczyną i zaproponuj konkretne słowa wykluczające.',
    },
    {
      label: 'Najpilniejsze terminy i kluczowe ryzyka',
      prompt:
        'Przeanalizuj najpilniejsze przetargi pod kątem terminów składania ofert oraz wskaż kluczowe wymagania i ryzyka. Zarekomenduj te, którymi warto zająć się natychmiast.',
    },
    {
      label: 'Zaproponuj wykluczenia słów kluczowych',
      prompt:
        'Na podstawie przetargów z tego raportu zaproponuj listę nowych słów wykluczających oraz korekt punktacji kategorii, aby zwiększyć trafność kolejnych pobrań.',
    },
  ],
  ENDPOINT_AUDIT: [
    {
      label: 'Oceń jakość danych i braki pól per endpoint',
      prompt:
        'Przeprowadź szczegółowy audyt jakości danych dla każdego źródła/endpointu w raporcie. Oceń braki terminów, zamawiających, jakość i długość opisów oraz wskaż najważniejsze problemy do naprawy.',
    },
    {
      label: 'Wskaż źródła z największym szumem i duplikatami',
      prompt:
        'Porównaj źródła/endpointy pod kątem szumu, duplikatów i jakości dopasowań. Wskaż, które endpointy dostarczają najbardziej wartościowe ogłoszenia, a które wymagają poprawy filtrowania.',
    },
    {
      label: 'Zaproponuj wykluczenia słów kluczowych',
      prompt:
        'Przeanalizuj powtarzające się nietrafne ogłoszenia per endpoint i zaproponuj konkretne wykluczenia słów kluczowych oraz usprawnienia konfiguracji źródeł.',
    },
  ],
};

function getConfidenceBadge(confidence) {
  const c = (confidence || 'MEDIUM').toUpperCase();
  if (c === 'HIGH') {
    return {
      label: 'WYSOKA',
      cls: 'bg-green-300 border-green-800 text-black',
    };
  }
  if (c === 'LOW') {
    return {
      label: 'NISKA',
      cls: 'bg-slate-200 border-slate-500 text-black',
    };
  }
  return {
    label: 'ŚREDNIA',
    cls: 'bg-amber-200 border-amber-700 text-black',
  };
}

function getSeverityBadge(severity) {
  const s = (severity || 'INFO').toUpperCase();
  if (s === 'ERROR') return 'bg-red-200 border-red-700 text-black';
  if (s === 'WARN') return 'bg-amber-200 border-amber-700 text-black';
  return 'bg-blue-100 border-blue-500 text-black';
}

function formatTokenCount(n) {
  return Number(n).toLocaleString('pl-PL');
}

function buildTokenTooltip(usage) {
  if (!usage) return '';
  const parts = [];
  if (usage.inputTokens != null) parts.push(`Wejście: ${formatTokenCount(usage.inputTokens)}`);
  if (usage.outputTokens != null) parts.push(`Wyjście: ${formatTokenCount(usage.outputTokens)}`);
  if (usage.thinkingTokens > 0) parts.push(`Myślenie: ${formatTokenCount(usage.thinkingTokens)}`);
  if (usage.cachedTokens > 0) parts.push(`Cache: ${formatTokenCount(usage.cachedTokens)}`);
  if (usage.totalTokens != null) parts.push(`Razem: ${formatTokenCount(usage.totalTokens)}`);
  return parts.join(' • ');
}

function TokenUsageStrip({ usage }) {
  if (!usage) return null;
  const hasInput = usage.inputTokens != null;
  const hasOutput = usage.outputTokens != null;
  const hasThinking = Number(usage.thinkingTokens) > 0;
  const hasCached = Number(usage.cachedTokens) > 0;
  const hasTotal = usage.totalTokens != null;

  if (!hasInput && !hasOutput && !hasThinking && !hasCached && !hasTotal) {
    return null;
  }

  const hasBreakdown = hasInput || hasOutput || hasThinking || hasCached;

  return (
    <div className="flex flex-wrap items-center gap-1.5 pt-1 text-[11px] font-bold">
      {hasInput && (
        <span className="px-2 py-0.5 rounded-md bg-blue-50 border border-blue-300 text-black">
          Wejście: <span className="font-mono font-extrabold">{formatTokenCount(usage.inputTokens)}</span>
        </span>
      )}
      {hasOutput && (
        <span className="px-2 py-0.5 rounded-md bg-emerald-50 border border-emerald-400 text-black">
          Wyjście: <span className="font-mono font-extrabold">{formatTokenCount(usage.outputTokens)}</span>
        </span>
      )}
      {hasThinking && (
        <span className="px-2 py-0.5 rounded-md bg-purple-100 border border-purple-400 text-black">
          Myślenie: <span className="font-mono font-extrabold">{formatTokenCount(usage.thinkingTokens)}</span>
        </span>
      )}
      {hasCached && (
        <span className="px-2 py-0.5 rounded-md bg-amber-100 border border-amber-400 text-black">
          Cache: <span className="font-mono font-extrabold">{formatTokenCount(usage.cachedTokens)}</span>
        </span>
      )}
      {hasTotal && (
        <span
          className={`px-2 py-0.5 rounded-md border text-black ${
            hasBreakdown
              ? 'bg-slate-200 border-slate-500 font-extrabold'
              : 'bg-slate-100 border-slate-300 font-bold'
          }`}
        >
          Razem: <span className="font-mono font-extrabold">{formatTokenCount(usage.totalTokens)}</span> tok.
        </span>
      )}
    </div>
  );
}

export default function AiAnalysisView() {
  const [runs, setRuns] = useState([]);
  const [allAiConfigs, setAllAiConfigs] = useState([]);
  const [categories, setCategories] = useState([]);
  const [history, setHistory] = useState([]);
  const [usageStatus, setUsageStatus] = useState(null);
  const [loadingInit, setLoadingInit] = useState(true);

  // Parametry nowej analizy
  const [selectedRunId, setSelectedRunId] = useState('');
  const [runPreview, setRunPreview] = useState(null);
  const [selectedConfigId, setSelectedConfigId] = useState('');
  const [modelName, setModelName] = useState('');
  const [fetchedModels, setFetchedModels] = useState([]);
  const [loadingModels, setLoadingModels] = useState(false);

  const [mode, setMode] = useState('TENDER_ANALYSIS');
  const [userPrompt, setUserPrompt] = useState(PRESETS_BY_MODE.TENDER_ANALYSIS[0].prompt);
  const [maxTenders, setMaxTenders] = useState(50);
  const [sourceFilter, setSourceFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [autoObserve, setAutoObserve] = useState(false);
  const [autoObserveLimit, setAutoObserveLimit] = useState(5);
  const [showFilters, setShowFilters] = useState(false);

  // Stan uruchomienia i aktywnego wyniku
  const [running, setRunning] = useState(false);
  const [error, setError] = useState('');
  const [activeAnalysis, setActiveAnalysis] = useState(null);
  const [loadingDetailId, setLoadingDetailId] = useState(null);

  // Zaznaczanie rekomendacji do ręcznego dodania do Obserwowanych
  const [selectedRecIds, setSelectedRecIds] = useState([]);
  const [observing, setObserving] = useState(false);
  const [observeFeedback, setObserveFeedback] = useState(null);

  // Modal szczegółów przetargu
  const [modalTender, setModalTender] = useState(null);
  const [loadingModalTender, setLoadingModalTender] = useState(false);

  const { confirmDialog, openConfirm, closeConfirm } = useConfirmDialog();
  const nowMs = useNowTick(60000);

  const accessibleAiConfigs = useAccessibleResources(RESOURCE_TYPES.AI, allAiConfigs);
  const activeAiConfigs = useMemo(
    () => accessibleAiConfigs.filter((c) => c.active !== false),
    [accessibleAiConfigs]
  );

  const applyDefaultSelectionForAnalysis = useCallback((detail) => {
    if (!detail || !Array.isArray(detail.recommendations)) {
      setSelectedRecIds([]);
      return;
    }
    const defaultIds = detail.recommendations
      .filter((r) => r.confidence === 'HIGH' && r.currentStatus !== 'INTERESTED')
      .map((r) => r.tenderId);
    setSelectedRecIds(defaultIds);
  }, []);

  const refreshHistory = useCallback(async () => {
    try {
      const data = await listAiAnalyses();
      setHistory(data);
    } catch (err) {
      console.error('Błąd odświeżania historii analiz AI:', err);
    }
  }, []);

  const refreshUsage = useCallback(async () => {
    try {
      const data = await getAiUsageStatus();
      setUsageStatus(data);
    } catch (err) {
      console.error('Błąd odświeżania statystyk zużycia AI:', err);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    Promise.all([
      getRuns().catch(() => []),
      getAiConfigs().catch(() => []),
      getKeywordCategories().catch(() => []),
      listAiAnalyses().catch(() => []),
      getAiUsageStatus().catch(() => null),
    ])
      .then(([runsData, configsData, catsData, historyData, usageData]) => {
        if (cancelled) return;
        const nonEmptyRuns = (runsData || []).filter((r) => (r.savedCount ?? 0) > 0);
        setRuns(runsData || []);
        setAllAiConfigs(configsData || []);
        setCategories(catsData || []);
        setHistory(historyData || []);
        setUsageStatus(usageData);

        if (nonEmptyRuns.length > 0) {
          setSelectedRunId(String(nonEmptyRuns[0].id));
        } else if (runsData && runsData.length > 0) {
          setSelectedRunId(String(runsData[0].id));
        }
      })
      .finally(() => {
        if (!cancelled) setLoadingInit(false);
      });

    return () => {
      cancelled = true;
    };
  }, []);

  // Domyślny wybór konfiguracji AI po załadowaniu dostępnych zasobów
  const effectiveConfigId = useMemo(() => {
    if (selectedConfigId && activeAiConfigs.some((c) => String(c.id) === String(selectedConfigId))) {
      return String(selectedConfigId);
    }
    const def = activeAiConfigs.find((c) => c.isDefault) || activeAiConfigs[0];
    return def ? String(def.id) : '';
  }, [selectedConfigId, activeAiConfigs]);

  const currentAiConfig = useMemo(
    () => activeAiConfigs.find((c) => String(c.id) === String(effectiveConfigId)) || null,
    [activeAiConfigs, effectiveConfigId]
  );

  const effectiveModelName = modelName || currentAiConfig?.defaultModel || '';

  const selectedConfigLimit = useMemo(() => {
    if (!usageStatus || !Array.isArray(usageStatus.configLimits) || !effectiveConfigId) {
      return null;
    }
    return (
      usageStatus.configLimits.find(
        (item) => String(item.aiConfigId) === String(effectiveConfigId)
      ) || null
    );
  }, [usageStatus, effectiveConfigId]);

  const limitState = useMemo(() => {
    const dailyUsed = Number(usageStatus?.dailyAnalysesUsed ?? 0);
    const dailyLimit =
      usageStatus?.dailyAnalysisLimit != null ? Number(usageStatus.dailyAnalysisLimit) : null;
    const monthlyUsed = Number(usageStatus?.monthlyTokensUsed ?? 0);
    const monthlyLimit =
      usageStatus?.monthlyTokenLimit != null ? Number(usageStatus.monthlyTokenLimit) : null;
    const configUsed = Number(selectedConfigLimit?.monthlyTokensUsed ?? 0);
    const configLimit =
      selectedConfigLimit?.monthlyTokenLimit != null
        ? Number(selectedConfigLimit.monthlyTokenLimit)
        : null;

    const dailyExceeded = dailyLimit != null && dailyUsed >= dailyLimit;
    const monthlyExceeded = monthlyLimit != null && monthlyUsed >= monthlyLimit;
    const configExceeded = configLimit != null && configUsed >= configLimit;

    let blockReason = '';
    if (dailyExceeded) {
      blockReason = `Wyczerpano dzienny limit analiz AI dla Twojego konta (${dailyUsed} / ${dailyLimit}).`;
    } else if (monthlyExceeded) {
      blockReason = `Wyczerpano miesięczny limit tokenów AI dla Twojego konta (${formatTokenCount(monthlyUsed)} / ${formatTokenCount(monthlyLimit)} tok.).`;
    } else if (configExceeded) {
      blockReason = `Wyczerpano miesięczny limit tokenów dla wybranego klucza „${selectedConfigLimit.name}” (${formatTokenCount(configUsed)} / ${formatTokenCount(configLimit)} tok.).`;
    }

    return {
      dailyUsed,
      dailyLimit,
      monthlyUsed,
      monthlyLimit,
      configUsed,
      configLimit,
      dailyExceeded,
      monthlyExceeded,
      configExceeded,
      blockReason,
    };
  }, [usageStatus, selectedConfigLimit]);

  // Podgląd wybranego raportu (źródła, liczba przetargów, estymator tokenów)
  useEffect(() => {
    if (!selectedRunId) {
      return;
    }
    let cancelled = false;
    previewRunForAi(selectedRunId)
      .then((data) => {
        if (!cancelled) {
          setRunPreview(data);
          setSourceFilter('');
        }
      })
      .catch(() => {
        if (!cancelled) setRunPreview(null);
      });
    return () => {
      cancelled = true;
    };
  }, [selectedRunId]);

  const activeRunPreview =
    selectedRunId && runPreview && String(runPreview.fetchRunId) === String(selectedRunId)
      ? runPreview
      : null;

  const handleSelectConfig = (nextId) => {
    setSelectedConfigId(nextId);
    const cfg = activeAiConfigs.find((c) => String(c.id) === String(nextId));
    setModelName(cfg?.defaultModel || '');
    setFetchedModels([]);
  };

  const handleLoadModels = async () => {
    if (!effectiveConfigId) return;
    setLoadingModels(true);
    setError('');
    try {
      const list = await fetchAiModels({ configId: Number(effectiveConfigId) });
      setFetchedModels(Array.isArray(list) ? list : []);
      if ((!effectiveModelName || effectiveModelName === '') && list && list.length > 0) {
        setModelName(list[0].id);
      }
    } catch (err) {
      setError(err?.response?.data?.message || 'Nie udało się pobrać listy modeli z API dostawcy.');
    } finally {
      setLoadingModels(false);
    }
  };

  const handleModeChange = (nextMode) => {
    setMode(nextMode);
    const prevPresets = PRESETS_BY_MODE[mode].map((p) => p.prompt);
    if (!userPrompt.trim() || prevPresets.includes(userPrompt.trim())) {
      setUserPrompt(PRESETS_BY_MODE[nextMode][0].prompt);
    }
  };

  const estimatedScope = useMemo(() => {
    const totalInRun = activeRunPreview?.totalTenders ?? 0;
    const cappedCount = Math.min(totalInRun, Math.max(1, Number(maxTenders) || 50));
    if (totalInRun === 0) {
      return { count: 0, tokens: 0 };
    }
    const ratio = cappedCount / totalInRun;
    const estTokens = Math.max(300, Math.round((activeRunPreview?.estimatedTokens || 1000) * ratio));
    return { count: cappedCount, tokens: estTokens };
  }, [activeRunPreview, maxTenders]);

  const handleRunAnalysis = async (e) => {
    e.preventDefault();
    setError('');
    setObserveFeedback(null);

    if (!selectedRunId) {
      setError('Wybierz raport do analizy.');
      return;
    }
    if (!effectiveConfigId) {
      setError('Brak przypisanego klucza AI — skontaktuj się z administratorem, aby uzyskać dostęp do modelu.');
      return;
    }
    if (limitState.blockReason) {
      setError(limitState.blockReason);
      return;
    }
    if (!effectiveModelName.trim()) {
      setError('Podaj nazwę modelu AI lub pobierz listę modeli.');
      return;
    }
    if (!userPrompt.trim()) {
      setError('Wpisz pytanie lub wybierz jeden z gotowych presetów.');
      return;
    }

    setRunning(true);
    try {
      const detail = await runAiAnalysis({
        fetchRunId: Number(selectedRunId),
        aiConfigId: Number(effectiveConfigId),
        modelName: effectiveModelName.trim(),
        mode,
        userPrompt: userPrompt.trim(),
        statusFilter: statusFilter === 'ALL' ? null : statusFilter,
        sourceFilter: sourceFilter || null,
        maxTenders: Math.max(1, Math.min(150, Number(maxTenders) || 50)),
        autoObserve,
        autoObserveLimit: Math.max(1, Math.min(20, Number(autoObserveLimit) || 5)),
      });
      setActiveAnalysis(detail);
      applyDefaultSelectionForAnalysis(detail);
      await Promise.all([refreshHistory(), refreshUsage()]);
      if (detail?.autoObservedIds && detail.autoObservedIds.length > 0) {
        window.dispatchEvent(new Event('observedUpdated'));
      }
    } catch (err) {
      setError(
        err?.response?.data?.message ||
          err?.message ||
          'Nie udało się wykonać analizy AI.'
      );
      refreshUsage();
    } finally {
      setRunning(false);
    }
  };

  const handleOpenHistoryItem = async (id) => {
    setError('');
    setObserveFeedback(null);
    setLoadingDetailId(id);
    try {
      const detail = await getAiAnalysis(id);
      setActiveAnalysis(detail);
      applyDefaultSelectionForAnalysis(detail);
    } catch (err) {
      setError(err?.response?.data?.message || 'Nie udało się wczytać zapisanej analizy.');
    } finally {
      setLoadingDetailId(null);
    }
  };

  const handleConfirmDeleteAnalysis = (item) => {
    openConfirm({
      title: 'Usuń analizę AI',
      message: `Czy na pewno chcesz usunąć zapisaną analizę z ${formatDateTimePl(item.createdAt)}?`,
      onConfirm: async () => {
        await deleteAiAnalysis(item.id);
        if (activeAnalysis?.id === item.id) {
          setActiveAnalysis(null);
          setSelectedRecIds([]);
        }
        await refreshHistory();
      },
    });
  };

  const toggleSelectRec = (tenderId) => {
    setSelectedRecIds((prev) =>
      prev.includes(tenderId) ? prev.filter((id) => id !== tenderId) : [...prev, tenderId]
    );
  };

  const handleObserveSelected = async () => {
    if (!activeAnalysis || selectedRecIds.length === 0) return;
    setObserving(true);
    setObserveFeedback(null);
    try {
      const res = await observeFromAiAnalysis(activeAnalysis.id, selectedRecIds);
      setObserveFeedback({
        success: true,
        text: res?.message || 'Dodano zaznaczone przetargi do Obserwowanych.',
      });
      const refreshed = await getAiAnalysis(activeAnalysis.id);
      setActiveAnalysis(refreshed);
      applyDefaultSelectionForAnalysis(refreshed);
      window.dispatchEvent(new Event('observedUpdated'));
    } catch (err) {
      setObserveFeedback({
        success: false,
        text: err?.response?.data?.message || 'Nie udało się dodać przetargów do Obserwowanych.',
      });
    } finally {
      setObserving(false);
    }
  };

  const handleOpenTenderById = async (tenderId) => {
    if (!activeAnalysis || !tenderId) return;
    setLoadingModalTender(true);
    try {
      const tender = await getTenderForAnalysis(activeAnalysis.id, tenderId);
      setModalTender(tender);
    } catch (err) {
      setError(
        err?.response?.data?.message ||
          `Nie udało się wczytać szczegółów przetargu #${tenderId}.`
      );
    } finally {
      setLoadingModalTender(false);
    }
  };

  const handleToggleModalTenderStatus = async (e, tender) => {
    e.stopPropagation();
    const nextStatus = tender.status === 'INTERESTED' ? 'NEW' : 'INTERESTED';
    try {
      let updated;
      if (nextStatus === 'INTERESTED' && activeAnalysis) {
        await observeFromAiAnalysis(activeAnalysis.id, [tender.id]);
        updated = await getTenderForAnalysis(activeAnalysis.id, tender.id);
      } else {
        updated = await updateTenderStatus(tender.id, nextStatus);
      }
      setModalTender(updated || { ...tender, status: nextStatus });
      window.dispatchEvent(new Event('observedUpdated'));
      if (activeAnalysis) {
        const refreshed = await getAiAnalysis(activeAnalysis.id);
        setActiveAnalysis(refreshed);
      }
    } catch (err) {
      console.error('Błąd zmiany statusu przetargu:', err);
    }
  };

  const selectableRecs = useMemo(
    () =>
      (activeAnalysis?.recommendations || []).filter(
        (r) => r.currentStatus !== 'INTERESTED'
      ),
    [activeAnalysis]
  );

  const presets = PRESETS_BY_MODE[mode] || PRESETS_BY_MODE.TENDER_ANALYSIS;

  return (
    <div className="space-y-6 text-black">
      {confirmDialog && (
        <ConfirmModal
          isOpen={true}
          open={true}
          title={confirmDialog.title}
          message={confirmDialog.message}
          description={confirmDialog.message}
          onConfirm={confirmDialog.onConfirm}
          onCancel={closeConfirm}
          onClose={closeConfirm}
        />
      )}

      <TenderDetailsModal
        tender={modalTender}
        categories={categories}
        nowMs={nowMs}
        onToggleStatus={handleToggleModalTenderStatus}
        onClose={() => setModalTender(null)}
      />

      {/* Nagłówek */}
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="flex items-start gap-2.5">
          <Sparkles size={28} className="text-blue-600 shrink-0 mt-0.5" />
          <div>
            <h2 className="text-2xl font-extrabold text-black">Analiza AI Raportów</h2>
            <p className="text-xs font-semibold text-black mt-0.5">
              Wybierz zapisany raport oraz konfigurację modelu AI, aby przeanalizować przetargi, wyłapać szum, ocenić jakość danych z endpointów i dodać najlepsze pozycje do Obserwowanych.
            </p>
          </div>
        </div>
        {loadingModalTender && (
          <span className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-blue-50 border border-blue-300 text-xs font-bold">
            <Loader2 size={14} className="animate-spin text-blue-600" /> Wczytywanie przetargu...
          </span>
        )}
      </div>

      {error && (
        <div className="p-3.5 bg-red-50 border-2 border-red-500 rounded-xl text-xs font-bold text-black flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <AlertCircle size={16} className="text-red-600 shrink-0" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={() => setError('')}
            className="p-0.5 rounded hover:bg-red-100 cursor-pointer"
          >
            <X size={14} />
          </button>
        </div>
      )}

      {/* Główny układ: Konfigurator + Wynik (lewa/główna) oraz Historia (prawa) */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-6 items-start">
        <div className="xl:col-span-8 space-y-6">
          {/* PANEL URUCHAMIANIA ANALIZY */}
          <form
            onSubmit={handleRunAnalysis}
            className="bg-white p-6 rounded-xl border-2 border-blue-600 shadow-xs space-y-5"
          >
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-blue-100 pb-4">
              <div className="flex items-center gap-2">
                <FileSearch size={20} className="text-blue-600" />
                <h3 className="text-lg font-extrabold text-black">Nowa analiza AI</h3>
              </div>

              {/* Przełącznik trybu */}
              <div className="inline-flex rounded-xl border-2 border-blue-600 overflow-hidden">
                <button
                  type="button"
                  onClick={() => handleModeChange('TENDER_ANALYSIS')}
                  className={`inline-flex items-center gap-1.5 px-3.5 py-1.5 text-xs font-extrabold cursor-pointer transition ${
                    mode === 'TENDER_ANALYSIS'
                      ? 'bg-blue-600 text-white'
                      : 'bg-white text-black hover:bg-blue-50'
                  }`}
                >
                  <Sparkles size={14} /> Analiza przetargów
                </button>
                <button
                  type="button"
                  onClick={() => handleModeChange('ENDPOINT_AUDIT')}
                  className={`inline-flex items-center gap-1.5 px-3.5 py-1.5 text-xs font-extrabold cursor-pointer transition ${
                    mode === 'ENDPOINT_AUDIT'
                      ? 'bg-blue-600 text-white'
                      : 'bg-white text-black hover:bg-blue-50'
                  }`}
                >
                  <Database size={14} /> Audyt endpointów
                </button>
              </div>
            </div>

            {loadingInit ? (
              <div className="py-6 text-center text-xs font-bold">
                Ładowanie raportów i konfiguracji AI...
              </div>
            ) : (
              <>
                {activeAiConfigs.length === 0 && (
                  <div className="p-4 bg-amber-50 border-2 border-amber-500 rounded-xl text-xs font-extrabold text-black flex items-start gap-2.5">
                    <AlertCircle size={18} className="text-amber-700 shrink-0 mt-0.5" />
                    <div>
                      <div>
                        Brak przypisanego klucza AI — skontaktuj się z administratorem, aby uzyskać dostęp do modelu.
                      </div>
                      <p className="text-[11px] font-semibold text-black/80 mt-0.5">
                        Uruchomienie analizy zostanie odblokowane po udostępnieniu aktywnej konfiguracji AI dla Twojej roli.
                      </p>
                    </div>
                  </div>
                )}

                {/* Wiersz 1: Wybór raportu + Konfiguracja AI + Model */}
                <div className="grid grid-cols-1 md:grid-cols-12 gap-4">
                  <div className="md:col-span-5">
                    <label className="block text-xs font-extrabold uppercase mb-1">
                      1. Wybierz raport (FetchRun)
                    </label>
                    <select
                      value={selectedRunId}
                      onChange={(e) => setSelectedRunId(e.target.value)}
                      className="w-full px-3 py-2 border border-blue-300 rounded-lg bg-white text-black font-bold text-xs"
                    >
                      {runs.length === 0 ? (
                        <option value="">Brak zapisanych raportów</option>
                      ) : (
                        runs.map((r) => (
                          <option key={r.id} value={r.id}>
                            #{r.userSeqNo ?? r.id} — {r.sourceType} ({r.savedCount} przetargów) —{' '}
                            {r.createdAt ? new Date(r.createdAt).toLocaleDateString('pl-PL') : ''}
                          </option>
                        ))
                      )}
                    </select>
                  </div>

                  <div className="md:col-span-4">
                    <label className="block text-xs font-extrabold uppercase mb-1">
                      2. Konfiguracja AI
                    </label>
                    <select
                      value={effectiveConfigId}
                      onChange={(e) => handleSelectConfig(e.target.value)}
                      className="w-full px-3 py-2 border border-blue-300 rounded-lg bg-white text-black font-bold text-xs"
                    >
                      {activeAiConfigs.length === 0 ? (
                        <option value="">Brak dostępnej konfiguracji AI</option>
                      ) : (
                        activeAiConfigs.map((cfg) => (
                          <option key={cfg.id} value={cfg.id}>
                            {cfg.name} ({cfg.provider})
                            {cfg.isDefault ? ' ★' : ''}
                          </option>
                        ))
                      )}
                    </select>
                  </div>

                  <div className="md:col-span-3">
                    <div className="flex items-center justify-between mb-1">
                      <label className="block text-xs font-extrabold uppercase">3. Model</label>
                      <button
                        type="button"
                        disabled={!effectiveConfigId || loadingModels}
                        onClick={handleLoadModels}
                        className="inline-flex items-center gap-1 text-[11px] font-extrabold text-blue-700 hover:underline disabled:opacity-40 cursor-pointer"
                      >
                        <RefreshCw size={11} className={loadingModels ? 'animate-spin' : ''} />
                        Pobierz
                      </button>
                    </div>
                    {fetchedModels.length > 0 ? (
                      <select
                        value={effectiveModelName}
                        onChange={(e) => setModelName(e.target.value)}
                        className="w-full px-3 py-2 border border-blue-300 rounded-lg bg-white text-black font-mono font-bold text-xs"
                      >
                        {!fetchedModels.some((m) => m.id === effectiveModelName) && effectiveModelName && (
                          <option value={effectiveModelName}>{effectiveModelName}</option>
                        )}
                        {fetchedModels.map((m) => (
                          <option key={m.id} value={m.id}>
                            {m.displayName && m.displayName !== m.id
                              ? `${m.displayName} (${m.id})`
                              : m.id}
                          </option>
                        ))}
                      </select>
                    ) : (
                      <input
                        type="text"
                        value={effectiveModelName}
                        onChange={(e) => setModelName(e.target.value)}
                        placeholder="np. gemini-2.5-flash"
                        className="w-full px-3 py-2 border border-blue-300 rounded-lg bg-white text-black font-mono text-xs font-bold"
                      />
                    )}
                  </div>
                </div>

                {/* Presety promptów */}
                <div className="space-y-2">
                  <div className="text-xs font-extrabold uppercase">Gotowe presety zapytań</div>
                  <div className="flex flex-wrap gap-2">
                    {presets.map((preset, idx) => {
                      const active = userPrompt.trim() === preset.prompt.trim();
                      return (
                        <button
                          key={idx}
                          type="button"
                          onClick={() => setUserPrompt(preset.prompt)}
                          className={`px-3 py-1.5 rounded-lg text-xs font-extrabold border transition cursor-pointer ${
                            active
                              ? 'bg-blue-600 text-white border-blue-700'
                              : 'bg-blue-50 hover:bg-blue-100 border-blue-300 text-black'
                          }`}
                        >
                          {preset.label}
                        </button>
                      );
                    })}
                  </div>
                </div>

                {/* Pole własnego zapytania */}
                <div>
                  <label className="block text-xs font-extrabold uppercase mb-1">
                    Pytanie / instrukcja analizy dla AI
                  </label>
                  <textarea
                    rows={3}
                    value={userPrompt}
                    onChange={(e) => setUserPrompt(e.target.value)}
                    placeholder="Opisz, na czym AI powinno się skupić..."
                    className="w-full px-3.5 py-2.5 border border-blue-300 rounded-xl bg-white text-black text-sm font-medium focus:outline-none focus:border-blue-600"
                  />
                </div>

                {/* Pasek opcjonalnych filtrów + estymator */}
                <div className="bg-slate-50 p-3.5 rounded-xl border border-blue-200 space-y-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <button
                      type="button"
                      onClick={() => setShowFilters((v) => !v)}
                      className="inline-flex items-center gap-1.5 text-xs font-extrabold text-blue-800 hover:underline cursor-pointer"
                    >
                      <SlidersHorizontal size={14} />
                      {showFilters ? 'Ukryj filtry zakresu' : 'Filtry zakresu (limit, źródło, status)'}
                    </button>

                    <div className="flex flex-wrap items-center gap-2 text-[11px] font-extrabold">
                      <span className="px-2.5 py-0.5 rounded-md bg-white border border-blue-300">
                        Przetargów do analizy: ~{estimatedScope.count}
                        {activeRunPreview ? ` / ${activeRunPreview.totalTenders}` : ''}
                      </span>
                      <span className="px-2.5 py-0.5 rounded-md bg-blue-100 border border-blue-400">
                        Szac. kontekst: ~{estimatedScope.tokens.toLocaleString('pl-PL')} tokenów
                      </span>
                    </div>
                  </div>

                  {showFilters && (
                    <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 pt-2 border-t border-blue-200">
                      <div>
                        <label className="block text-[11px] font-extrabold uppercase mb-1">
                          Limit TOP N (po score)
                        </label>
                        <input
                          type="number"
                          min="1"
                          max="150"
                          value={maxTenders}
                          onChange={(e) => setMaxTenders(e.target.value)}
                          className="w-full px-3 py-1.5 border border-blue-300 rounded-lg bg-white text-black font-bold text-xs"
                        />
                      </div>

                      <div>
                        <label className="block text-[11px] font-extrabold uppercase mb-1">
                          Źródło / endpoint
                        </label>
                        <select
                          value={sourceFilter}
                          onChange={(e) => setSourceFilter(e.target.value)}
                          className="w-full px-3 py-1.5 border border-blue-300 rounded-lg bg-white text-black font-bold text-xs"
                        >
                          <option value="">Wszystkie źródła</option>
                          {(activeRunPreview?.availableSources || []).map((src) => (
                            <option key={src} value={src}>
                              {src}
                            </option>
                          ))}
                        </select>
                      </div>

                      <div>
                        <label className="block text-[11px] font-extrabold uppercase mb-1">
                          Status przetargu
                        </label>
                        <select
                          value={statusFilter}
                          onChange={(e) => setStatusFilter(e.target.value)}
                          className="w-full px-3 py-1.5 border border-blue-300 rounded-lg bg-white text-black font-bold text-xs"
                        >
                          <option value="ALL">Wszystkie statusy</option>
                          <option value="NEW">Tylko NEW</option>
                          <option value="INTERESTED">Tylko INTERESTED</option>
                        </select>
                      </div>
                    </div>
                  )}
                </div>

                {/* Pasek statusu zużycia i limitów AI */}
                {usageStatus && (
                  <div
                    className={`p-3 rounded-xl border text-xs space-y-2 ${
                      limitState.blockReason
                        ? 'bg-red-50 border-2 border-red-600'
                        : 'bg-blue-50/60 border-blue-200'
                    }`}
                  >
                    <div className="flex flex-wrap items-center gap-2 font-bold">
                      <span className="inline-flex items-center gap-1 font-extrabold text-black">
                        <Gauge size={14} className={limitState.blockReason ? 'text-red-600' : 'text-blue-600'} />
                        Zużycie i limity AI:
                      </span>
                      <span
                        className={`px-2 py-0.5 rounded-md border font-mono text-[11px] font-extrabold ${
                          limitState.dailyExceeded
                            ? 'bg-red-200 border-red-700 text-black'
                            : 'bg-white border-blue-300 text-black'
                        }`}
                      >
                        Dziś: {limitState.dailyUsed}
                        {limitState.dailyLimit != null
                          ? ` / ${limitState.dailyLimit} analiz`
                          : ' analiz (bez limitu)'}
                      </span>
                      <span
                        className={`px-2 py-0.5 rounded-md border font-mono text-[11px] font-extrabold ${
                          limitState.monthlyExceeded
                            ? 'bg-red-200 border-red-700 text-black'
                            : 'bg-white border-blue-300 text-black'
                        }`}
                      >
                        Miesiąc (konto): {formatTokenCount(limitState.monthlyUsed)}
                        {limitState.monthlyLimit != null
                          ? ` / ${formatTokenCount(limitState.monthlyLimit)} tok.`
                          : ' tok. (bez limitu)'}
                      </span>
                      {selectedConfigLimit && limitState.configLimit != null && (
                        <span
                          className={`px-2 py-0.5 rounded-md border font-mono text-[11px] font-extrabold ${
                            limitState.configExceeded
                              ? 'bg-red-200 border-red-700 text-black'
                              : 'bg-white border-blue-300 text-black'
                          }`}
                        >
                          Klucz ({selectedConfigLimit.name}): {formatTokenCount(limitState.configUsed)} /{' '}
                          {formatTokenCount(limitState.configLimit)} tok.
                        </span>
                      )}
                    </div>
                    {limitState.blockReason && (
                      <div className="flex items-center gap-1.5 text-[11px] font-extrabold text-red-800">
                        <AlertCircle size={14} className="shrink-0" />
                        <span>{limitState.blockReason}</span>
                      </div>
                    )}
                  </div>
                )}

                {/* Tryb hybrydowy (opt-in) + przycisk uruchomienia */}
                <div className="flex flex-wrap items-center justify-between gap-4 pt-2 border-t border-blue-100">
                  <div className="flex flex-wrap items-center gap-3">
                    <label className="inline-flex items-center gap-2 text-xs font-extrabold cursor-pointer select-none">
                      <input
                        type="checkbox"
                        checked={autoObserve}
                        onChange={(e) => setAutoObserve(e.target.checked)}
                        className="w-4 h-4 accent-blue-600 cursor-pointer"
                      />
                      <ShieldCheck size={15} className="text-green-700 shrink-0" />
                      <span>Automatycznie dodaj do obserwowanych (tylko wysoka pewność)</span>
                    </label>

                    {autoObserve && (
                      <label className="inline-flex items-center gap-1.5 text-xs font-bold">
                        <span>Max szt.:</span>
                        <input
                          type="number"
                          min="1"
                          max="20"
                          value={autoObserveLimit}
                          onChange={(e) => setAutoObserveLimit(e.target.value)}
                          className="w-16 px-2 py-1 border border-blue-400 rounded-lg bg-white text-black font-extrabold text-xs text-center"
                        />
                      </label>
                    )}
                  </div>

                  <button
                    type="submit"
                    disabled={
                      running ||
                      !selectedRunId ||
                      !effectiveConfigId ||
                      !effectiveModelName.trim() ||
                      Boolean(limitState.blockReason)
                    }
                    className="inline-flex items-center gap-2 px-6 py-2.5 bg-blue-600 hover:bg-blue-700 disabled:opacity-50 disabled:cursor-not-allowed text-white font-extrabold rounded-xl text-sm shadow-xs cursor-pointer transition"
                  >
                    {running ? <Loader2 size={17} className="animate-spin" /> : <Play size={17} />}
                    {running ? 'Analizowanie przez AI...' : 'Uruchom analizę AI'}
                  </button>
                </div>
              </>
            )}
          </form>

          {/* WIDOK WYNIKU ANALIZY */}
          {activeAnalysis ? (
            <div className="space-y-6">
              {/* Karta wyniku Markdown */}
              <div className="bg-white p-6 rounded-xl border-2 border-blue-600 shadow-xs space-y-4">
                <div className="flex flex-wrap items-start justify-between gap-3 border-b border-blue-100 pb-4">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span
                        className={`px-2.5 py-0.5 rounded-md text-[11px] font-extrabold border-2 ${
                          activeAnalysis.mode === 'ENDPOINT_AUDIT'
                            ? 'bg-purple-200 border-purple-700 text-black'
                            : 'bg-blue-100 border-blue-600 text-black'
                        }`}
                      >
                        {activeAnalysis.mode === 'ENDPOINT_AUDIT'
                          ? 'AUDYT ENDPOINTÓW'
                          : 'ANALIZA PRZETARGÓW'}
                      </span>
                      {activeAnalysis.fetchRunLabel && (
                        <span className="px-2.5 py-0.5 rounded-md bg-slate-100 border border-slate-300 text-xs font-extrabold">
                          Raport: {activeAnalysis.fetchRunLabel}
                        </span>
                      )}
                      <span className="px-2.5 py-0.5 rounded-md bg-slate-100 border border-blue-200 text-xs font-mono font-bold">
                        {activeAnalysis.modelName}
                      </span>
                      <span className="px-2.5 py-0.5 rounded-md bg-blue-50 border border-blue-200 text-xs font-bold">
                        Przeanalizowano: {activeAnalysis.analyzedTendersCount} szt.
                      </span>
                    </div>
                    <TokenUsageStrip usage={activeAnalysis.usage} />
                    <p className="text-xs font-semibold text-slate-600 mt-2">
                      Pytanie: „{activeAnalysis.userPrompt}” •{' '}
                      {formatDateTimePl(activeAnalysis.createdAt)}
                    </p>
                  </div>

                  <button
                    type="button"
                    onClick={() => downloadAnalysisMarkdown(activeAnalysis)}
                    title="Pobierz pełny wynik analizy wraz z metadanymi i rekomendacjami jako plik Markdown (.md)"
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-white hover:bg-blue-50 border-2 border-blue-600 text-black font-extrabold rounded-xl text-xs cursor-pointer shrink-0 transition"
                  >
                    <Download size={15} className="text-blue-600" />
                    Pobierz .md
                  </button>
                </div>

                {activeAnalysis.autoObservedIds && activeAnalysis.autoObservedIds.length > 0 && (
                  <div className="p-3 bg-green-50 border-2 border-green-700 rounded-xl text-xs font-extrabold text-black flex items-center gap-2">
                    <CheckCircle2 size={16} className="text-green-700 shrink-0" />
                    <span>
                      Tryb hybrydowy dodał automatycznie {activeAnalysis.autoObservedIds.length}{' '}
                      przetarg(ów) o wysokiej pewności do zakładki Obserwowane.
                    </span>
                  </div>
                )}

                <div className="p-4 bg-slate-50 border border-blue-200 rounded-xl">
                  <AiMarkdownResult
                    markdown={activeAnalysis.resultMarkdown}
                    onOpenTenderId={handleOpenTenderById}
                  />
                </div>
              </div>

              {/* SEKCJA: PROPONOWANE DO OBSERWOWANYCH */}
              <div className="bg-white p-6 rounded-xl border-2 border-blue-600 shadow-xs space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-3 border-b border-blue-100 pb-3">
                  <div className="flex items-center gap-2">
                    <BookmarkCheck size={20} className="text-blue-600" />
                    <div>
                      <h3 className="text-base font-extrabold text-black">
                        Proponowane do obserwowanych ({activeAnalysis.recommendations?.length || 0})
                      </h3>
                      <p className="text-xs font-semibold text-slate-600">
                        Kliknij tytuł lub ID, aby podejrzeć pełne ogłoszenie. Zaznacz wybrane pozycje i dodaj je jednym kliknięciem.
                      </p>
                    </div>
                  </div>

                  {selectableRecs.length > 0 && (
                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        type="button"
                        onClick={() => setSelectedRecIds(selectableRecs.map((r) => r.tenderId))}
                        className="px-2.5 py-1.5 text-xs font-bold bg-blue-50 border border-blue-300 rounded-lg hover:bg-blue-100 cursor-pointer"
                      >
                        Zaznacz wszystkie
                      </button>
                      <button
                        type="button"
                        onClick={() => setSelectedRecIds([])}
                        className="px-2.5 py-1.5 text-xs font-bold bg-white border border-blue-300 rounded-lg hover:bg-blue-50 cursor-pointer"
                      >
                        Odznacz
                      </button>
                      <button
                        type="button"
                        disabled={observing || selectedRecIds.length === 0}
                        onClick={handleObserveSelected}
                        className="inline-flex items-center gap-1.5 px-4 py-1.5 bg-green-400 hover:bg-green-500 disabled:opacity-40 border-2 border-green-800 text-black font-extrabold rounded-lg text-xs cursor-pointer transition"
                      >
                        {observing ? (
                          <Loader2 size={14} className="animate-spin" />
                        ) : (
                          <BookmarkCheck size={14} />
                        )}
                        Dodaj zaznaczone do obserwowanych ({selectedRecIds.length})
                      </button>
                    </div>
                  )}
                </div>

                {observeFeedback && (
                  <div
                    className={`p-3 rounded-xl border text-xs font-extrabold flex items-center justify-between gap-2 ${
                      observeFeedback.success
                        ? 'bg-green-50 border-green-700 text-black'
                        : 'bg-red-50 border-red-600 text-black'
                    }`}
                  >
                    <div className="flex items-center gap-2">
                      {observeFeedback.success ? (
                        <CheckCircle2 size={15} className="text-green-700 shrink-0" />
                      ) : (
                        <AlertCircle size={15} className="text-red-600 shrink-0" />
                      )}
                      <span>{observeFeedback.text}</span>
                    </div>
                    <button
                      type="button"
                      onClick={() => setObserveFeedback(null)}
                      className="p-0.5 rounded hover:bg-black/10 cursor-pointer"
                    >
                      <X size={14} />
                    </button>
                  </div>
                )}

                {!activeAnalysis.recommendations || activeAnalysis.recommendations.length === 0 ? (
                  <div className="p-5 rounded-xl border-2 border-dashed border-blue-200 text-center text-xs font-semibold text-slate-600">
                    Model AI nie wskazał w tej analizie przetargów do dodania do obserwowanych.
                  </div>
                ) : (
                  <div className="space-y-2.5">
                    {activeAnalysis.recommendations.map((rec) => {
                      const isObserved = rec.currentStatus === 'INTERESTED';
                      const isDiscarded = rec.currentStatus === 'DISCARDED';
                      const checked = selectedRecIds.includes(rec.tenderId);
                      const confBadge = getConfidenceBadge(rec.confidence);

                      return (
                        <div
                          key={rec.tenderId}
                          className={`p-3.5 rounded-xl border-2 transition ${
                            checked
                              ? 'bg-blue-50/70 border-blue-600'
                              : isObserved
                              ? 'bg-green-50/40 border-green-400'
                              : 'bg-white border-blue-200 hover:border-blue-400'
                          }`}
                        >
                          <div className="flex items-start gap-3">
                            <input
                              type="checkbox"
                              disabled={isObserved}
                              checked={isObserved ? true : checked}
                              onChange={() => toggleSelectRec(rec.tenderId)}
                              className="w-4 h-4 mt-1 accent-blue-600 cursor-pointer disabled:opacity-50 shrink-0"
                            />

                            <div className="flex-1 min-w-0 space-y-1">
                              <div className="flex flex-wrap items-center gap-1.5">
                                <button
                                  type="button"
                                  onClick={() => handleOpenTenderById(rec.tenderId)}
                                  className="px-2 py-0.5 rounded bg-blue-100 hover:bg-blue-200 border border-blue-500 font-mono text-[11px] font-extrabold text-blue-900 cursor-pointer"
                                >
                                  #{rec.tenderId}
                                </button>
                                {rec.externalId && (
                                  <span className="px-2 py-0.5 rounded bg-slate-100 border border-slate-300 font-mono text-[11px] font-bold">
                                    {rec.externalId}
                                  </span>
                                )}
                                <span
                                  className={`px-2 py-0.5 rounded border text-[10px] font-extrabold ${confBadge.cls}`}
                                >
                                  Pewność: {confBadge.label}
                                </span>
                                <span className="px-2 py-0.5 rounded bg-blue-50 border border-blue-300 text-[11px] font-extrabold">
                                  {rec.score ?? 0} pkt
                                </span>
                                {rec.source && (
                                  <span className="px-2 py-0.5 rounded bg-slate-100 border border-blue-200 text-[11px] font-bold">
                                    {rec.source}
                                  </span>
                                )}

                                {rec.autoObserved ? (
                                  <span className="px-2 py-0.5 rounded-full bg-green-300 border border-green-800 text-[10px] font-extrabold text-black">
                                    Dodano automatycznie
                                  </span>
                                ) : isObserved ? (
                                  <span className="px-2 py-0.5 rounded-full bg-green-200 border border-green-700 text-[10px] font-extrabold text-black">
                                    Już obserwowane
                                  </span>
                                ) : isDiscarded ? (
                                  <span className="px-2 py-0.5 rounded-full bg-red-200 border border-red-700 text-[10px] font-extrabold text-black">
                                    Odrzucone
                                  </span>
                                ) : null}
                              </div>

                              <button
                                type="button"
                                onClick={() => handleOpenTenderById(rec.tenderId)}
                                className="text-left font-extrabold text-sm text-black hover:underline cursor-pointer block"
                              >
                                {rec.title}
                              </button>

                              {rec.reason && (
                                <p className="text-xs font-medium text-black/85 leading-snug">
                                  {rec.reason}
                                </p>
                              )}
                            </div>

                            <button
                              type="button"
                              onClick={() => handleOpenTenderById(rec.tenderId)}
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-white border border-blue-400 hover:bg-blue-50 rounded-lg text-xs font-bold cursor-pointer shrink-0"
                            >
                              <Eye size={13} /> Szczegóły
                            </button>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>

              {/* SEKCJA: STATYSTYKI JAKOŚCI ENDPOINTÓW I WNIOSKI */}
              {((activeAnalysis.endpointStats && activeAnalysis.endpointStats.length > 0) ||
                (activeAnalysis.endpointFindings && activeAnalysis.endpointFindings.length > 0)) && (
                <div className="bg-white p-6 rounded-xl border border-blue-200 shadow-xs space-y-4">
                  <div className="flex items-center gap-2 border-b border-blue-100 pb-3">
                    <BarChart3 size={20} className="text-blue-600" />
                    <h3 className="text-base font-extrabold text-black">
                      Jakość danych per endpoint / źródło
                    </h3>
                  </div>

                  {activeAnalysis.endpointStats && activeAnalysis.endpointStats.length > 0 && (
                    <div className="rounded-xl border border-blue-200 overflow-x-auto">
                      <table className="w-full text-left border-collapse text-xs">
                        <thead>
                          <tr className="bg-blue-600 text-white">
                            <th className="p-3 font-bold">Źródło / Endpoint</th>
                            <th className="p-3 font-bold text-center">Przetargi</th>
                            <th className="p-3 font-bold text-center">Brak terminu</th>
                            <th className="p-3 font-bold text-center">Brak zamaw.</th>
                            <th className="p-3 font-bold text-center">Krótki/brak opisu</th>
                            <th className="p-3 font-bold text-center">Śr. opis (zn.)</th>
                            <th className="p-3 font-bold text-center">Duplikaty tyt.</th>
                            <th className="p-3 font-bold text-center">Jakość</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-blue-100">
                          {activeAnalysis.endpointStats.map((st, idx) => (
                            <tr key={idx} className="hover:bg-blue-50/40">
                              <td className="p-3 font-extrabold">{st.source}</td>
                              <td className="p-3 text-center font-bold">{st.tendersCount}</td>
                              <td className="p-3 text-center font-semibold">
                                {st.missingDeadlinePct}%
                              </td>
                              <td className="p-3 text-center font-semibold">
                                {st.missingOrganizationPct}%
                              </td>
                              <td className="p-3 text-center font-semibold">
                                {st.missingDescriptionPct}%
                              </td>
                              <td className="p-3 text-center font-mono">
                                {st.avgDescriptionLength}
                              </td>
                              <td className="p-3 text-center font-bold">
                                {st.duplicateTitlesCount}
                              </td>
                              <td className="p-3 text-center">
                                <span
                                  className={`px-2 py-0.5 rounded font-extrabold border ${
                                    st.qualityScore >= 75
                                      ? 'bg-green-200 border-green-700'
                                      : st.qualityScore >= 45
                                      ? 'bg-amber-200 border-amber-700'
                                      : 'bg-red-200 border-red-700'
                                  }`}
                                >
                                  {st.qualityScore}/100
                                </span>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}

                  {activeAnalysis.endpointFindings && activeAnalysis.endpointFindings.length > 0 && (
                    <div className="space-y-2">
                      <div className="text-xs font-extrabold uppercase">Wnioski AI per endpoint</div>
                      {activeAnalysis.endpointFindings.map((f, idx) => (
                        <div
                          key={idx}
                          className="p-3 rounded-xl bg-slate-50 border border-blue-200 flex items-start gap-2.5 text-xs"
                        >
                          <span
                            className={`px-2 py-0.5 rounded border text-[10px] font-extrabold shrink-0 ${getSeverityBadge(
                              f.severity
                            )}`}
                          >
                            {f.severity}
                          </span>
                          <div>
                            <span className="font-extrabold">{f.source}: </span>
                            <span className="font-medium">{f.finding}</span>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </div>
          ) : (
            <div className="bg-white p-10 rounded-2xl border-2 border-dashed border-blue-300 text-center space-y-2">
              <Sparkles size={28} className="mx-auto text-blue-600" />
              <div className="font-extrabold text-base text-black">
                Wybierz raport i uruchom pierwszą analizę AI
              </div>
              <p className="text-xs font-semibold text-slate-600 max-w-lg mx-auto">
                Możesz także kliknąć dowolną wcześniejszą analizę z panelu historii po prawej stronie, aby wrócić do wyników i rekomendacji.
              </p>
            </div>
          )}
        </div>

        {/* PANEL HISTORII ANALIZ */}
        <div className="xl:col-span-4 bg-white p-5 rounded-xl border border-blue-200 shadow-xs space-y-4">
          <div className="flex items-center justify-between border-b border-blue-100 pb-3">
            <div className="flex items-center gap-2">
              <History size={18} className="text-blue-600" />
              <h3 className="text-base font-extrabold text-black">
                Historia analiz ({history.length})
              </h3>
            </div>
          </div>

          {history.length === 0 ? (
            <div className="p-6 text-center text-xs font-semibold text-slate-600">
              Brak zapisanych analiz AI.
            </div>
          ) : (
            <div className="space-y-2.5 max-h-[75vh] overflow-y-auto pr-1">
              {history.map((item) => {
                const isSelected = activeAnalysis?.id === item.id;
                const isLoading = loadingDetailId === item.id;
                return (
                  <div
                    key={item.id}
                    onClick={() => handleOpenHistoryItem(item.id)}
                    className={`p-3.5 rounded-xl border-2 cursor-pointer transition space-y-1.5 ${
                      isSelected
                        ? 'bg-blue-50 border-blue-600'
                        : 'bg-white border-blue-100 hover:border-blue-400 hover:bg-slate-50'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span
                          className={`px-2 py-0.5 rounded text-[10px] font-extrabold border ${
                            item.mode === 'ENDPOINT_AUDIT'
                              ? 'bg-purple-200 border-purple-700 text-black'
                              : 'bg-blue-100 border-blue-500 text-black'
                          }`}
                        >
                          {item.mode === 'ENDPOINT_AUDIT' ? 'AUDYT' : 'ANALIZA'}
                        </span>
                        {item.fetchRunSeqNo && (
                          <span className="px-1.5 py-0.5 rounded bg-slate-100 border border-slate-300 font-mono text-[10px] font-bold">
                            Raport #{item.fetchRunSeqNo}
                          </span>
                        )}
                        {item.autoObservedCount > 0 && (
                          <span className="px-1.5 py-0.5 rounded bg-green-200 border border-green-700 text-[10px] font-extrabold">
                            Auto +{item.autoObservedCount}
                          </span>
                        )}
                      </div>

                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          handleConfirmDeleteAnalysis(item);
                        }}
                        title="Usuń analizę"
                        className="p-1 rounded text-slate-500 hover:text-red-700 hover:bg-red-100 cursor-pointer shrink-0"
                      >
                        <Trash2 size={13} />
                      </button>
                    </div>

                    <div className="text-xs font-extrabold text-black line-clamp-2">
                      {item.userPrompt}
                    </div>

                    <div className="flex flex-wrap items-center justify-between gap-1 text-[11px] font-semibold text-slate-600 pt-1">
                      <span className="font-mono truncate max-w-[140px]">{item.modelName}</span>
                      <span className="inline-flex items-center gap-1.5">
                        {item.totalTokens != null && (
                          <span
                            title={buildTokenTooltip(item)}
                            className="px-1.5 py-0.5 rounded bg-slate-100 border border-slate-300 font-mono text-[10px] font-bold text-black"
                          >
                            {formatTokenCount(item.totalTokens)} tok.
                          </span>
                        )}
                        {isLoading ? (
                          <Loader2 size={12} className="inline animate-spin text-blue-600" />
                        ) : (
                          `${item.recommendationsCount} rek. • ${
                            item.createdAt
                              ? new Date(item.createdAt).toLocaleString('pl-PL', {
                                  day: '2-digit',
                                  month: '2-digit',
                                  hour: '2-digit',
                                  minute: '2-digit',
                                })
                              : ''
                          }`
                        )}
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
