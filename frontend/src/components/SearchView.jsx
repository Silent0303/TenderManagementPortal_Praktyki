import { useState, useEffect, useMemo } from 'react';
import api from '../api';
import {
  Play,
  Globe,
  KeyRound,
  CheckCircle2,
  XCircle,
  Loader2,
  ListChecks,
  Code2,
  AlertCircle,
  X,
} from 'lucide-react';
import { parseKeywordsString } from './keywords/keywordUtils';
import CategoryQueryEditor from './common/CategoryQueryEditor';
import { parseCategoryQuery } from './common/categoryQueryUtils';
import { RESOURCE_TYPES, filterAccessibleResources } from '../rolesStore';
import { useAccessibleResources } from '../hooks/useAccessibleResources';
import { getKeywordCategories } from '../services/keywordsApi';

export default function SearchView() {
  const [allEndpoints, setAllEndpoints] = useState([]);
  const [allCategories, setAllCategories] = useState([]);

  const [selectedEndpointIds, setSelectedEndpointIds] = useState([]);
  const [selectedCategoryIds, setSelectedCategoryIds] = useState([]);
  // Osobny tryb OR / AND dla każdej kategorii: { [catId]: 'OR' | 'AND' }
  const [categoryMatchModes, setCategoryMatchModes] = useState({});
  const [useCategoryQuery, setUseCategoryQuery] = useState(false);
  const [categoryQuery, setCategoryQuery] = useState('');
  const [abortOnEndpointError, setAbortOnEndpointError] = useState(false);

  const [running, setRunning] = useState(false);
  const [runResult, setRunResult] = useState(null);
  const [searchError, setSearchError] = useState('');

  const endpoints = useAccessibleResources(RESOURCE_TYPES.ENDPOINT, allEndpoints);
  const categories = useAccessibleResources(RESOURCE_TYPES.KEYWORD, allCategories);

  const effectiveSelectedEndpointIds = useMemo(() => {
    const allowedEpIds = new Set(endpoints.map((e) => e.id));
    return selectedEndpointIds.filter((id) => allowedEpIds.has(id));
  }, [endpoints, selectedEndpointIds]);

  const effectiveSelectedCategoryIds = useMemo(() => {
    const allowedCatIds = new Set(categories.map((c) => c.id));
    return selectedCategoryIds.filter((id) => allowedCatIds.has(id));
  }, [categories, selectedCategoryIds]);

  useEffect(() => {
    let cancelled = false;
    Promise.all([api.get('/search/sources'), getKeywordCategories()])
      .then(([epRes, kwData]) => {
        if (cancelled) return;
        const epList = epRes.data || [];
        const kwList = kwData || [];

        setAllEndpoints(epList);
        setAllCategories(kwList);

        const accessibleEp = filterAccessibleResources(RESOURCE_TYPES.ENDPOINT, epList);
        const accessibleKw = filterAccessibleResources(RESOURCE_TYPES.KEYWORD, kwList);

        setSelectedEndpointIds(accessibleEp.filter((e) => e.isActive).map((e) => e.id));
        setSelectedCategoryIds(accessibleKw.map((k) => k.id));

        const initialModes = {};
        kwList.forEach((k) => {
          initialModes[k.id] = 'OR';
        });
        setCategoryMatchModes(initialModes);
      })
      .catch((err) => {
        console.error('Błąd ładowania konfiguracji wyszukiwarki:', err);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const toggleEndpoint = (id) => {
    setSelectedEndpointIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  };

  const toggleCategory = (id) => {
    setSelectedCategoryIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  };

  const toggleCategoryMode = (e, catId) => {
    e.preventDefault();
    e.stopPropagation();
    setCategoryMatchModes((prev) => ({
      ...prev,
      [catId]: prev[catId] === 'AND' ? 'OR' : 'AND',
    }));
  };

  const parsedQuery = useMemo(
    () => parseCategoryQuery(categoryQuery, categories),
    [categoryQuery, categories]
  );

  const canRunSearch =
    effectiveSelectedEndpointIds.length > 0 &&
    (!useCategoryQuery || parsedQuery.valid);

  const handleRunFetch = async () => {
    setRunResult(null);
    setSearchError('');
    if (!canRunSearch) return;

    setRunning(true);
    try {
      const res = await api.post('/search/run', {
        endpointIds: effectiveSelectedEndpointIds,
        keywordCategoryIds: useCategoryQuery
          ? categories.map((c) => c.id)
          : effectiveSelectedCategoryIds,
        matchMode: 'OR',
        categoryMatchModes,
        useCategoryQuery,
        categoryQuery: useCategoryQuery ? categoryQuery.trim() : null,
        abortOnEndpointError,
      });
      setRunResult(res.data);
      if (!res.data?.aborted) {
        window.dispatchEvent(new Event('reportsUpdated'));
        window.dispatchEvent(new Event('observedUpdated'));
      }
    } catch (err) {
      setSearchError(err?.response?.data?.message || 'Błąd uruchamiania pobierania.');
      console.error('Błąd uruchamiania pobierania:', err);
    } finally {
      setRunning(false);
    }
  };

  return (
    <div className="space-y-6 text-black">
      <div className="bg-white p-6 rounded-xl border-2 border-blue-600 shadow-xs space-y-4">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div>
            <h2 className="text-2xl font-extrabold text-black">Wyszukiwarka Przetargów</h2>
            <p className="text-sm font-medium text-black mt-1">
              Wybierz źródła danych oraz kategorie słów kluczowych (ustaw OR/AND osobno dla każdej kategorii), a następnie uruchom pobieranie.
            </p>
          </div>

          <button
            type="button"
            onClick={handleRunFetch}
            disabled={running || !canRunSearch}
            className="flex items-center justify-center gap-2.5 px-6 py-3.5 bg-blue-600 hover:bg-blue-700 disabled:opacity-50 text-white font-extrabold rounded-xl shadow-sm transition cursor-pointer text-base shrink-0"
          >
            {running ? <Loader2 size={20} className="animate-spin" /> : <Play size={20} />}
            {running ? 'Trwa pobieranie...' : 'Uruchom pobieranie'}
          </button>
        </div>

        <div className="pt-3 border-t border-blue-100">
          <label className="inline-flex items-center gap-2 text-xs font-extrabold text-black cursor-pointer select-none">
            <input
              type="checkbox"
              checked={abortOnEndpointError}
              onChange={(e) => setAbortOnEndpointError(e.target.checked)}
              className="w-4 h-4 accent-blue-600 cursor-pointer"
            />
            <AlertCircle size={14} className="text-amber-700 shrink-0" />
            <span>
              Nie zapisuj i nie twórz raportu, jeśli w którymkolwiek endpoincie wystąpi błąd
            </span>
          </label>
        </div>
      </div>

      {searchError && (
        <div className="p-3.5 bg-red-50 border border-red-500 rounded-xl text-xs font-bold text-black flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <AlertCircle size={16} className="text-red-600 shrink-0" />
            <span>{searchError}</span>
          </div>
          <button
            type="button"
            onClick={() => setSearchError('')}
            className="p-0.5 rounded hover:bg-red-100 cursor-pointer"
          >
            <X size={14} />
          </button>
        </div>
      )}

      {runResult && (
        <div
          className={`bg-white p-5 rounded-xl border-2 shadow-xs space-y-4 ${
            runResult.aborted ? 'border-red-600' : 'border-green-700'
          }`}
        >
          <div
            className={`flex items-center justify-between border-b pb-3 ${
              runResult.aborted ? 'border-red-200' : 'border-green-200'
            }`}
          >
            <h3 className="text-lg font-extrabold text-black">
              {runResult.aborted
                ? 'Pobieranie przerwane — błąd endpointu (nie utworzono raportu)'
                : 'Wynik pobierania i analizy'}
            </h3>
            <button
              onClick={() => setRunResult(null)}
              className="text-xs font-bold px-2.5 py-1 border border-blue-300 rounded hover:bg-blue-50 cursor-pointer"
            >
              Zamknij wynik
            </button>
          </div>

          {runResult.aborted ? (
            <div className="p-3.5 bg-red-50 border border-red-500 rounded-lg text-xs font-bold text-black flex items-center gap-2">
              <AlertCircle size={16} className="text-red-600 shrink-0" />
              <span>
                Wystąpił błąd podczas pobierania z jednego z endpointów. Ponieważ zaznaczono opcję przerywania przy błędzie, nie zapisano żadnych przetargów i nie utworzono raportu.
              </span>
            </div>
          ) : (
            <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-6 gap-3">
              <div className="p-3.5 bg-blue-50 border border-blue-300 rounded-lg">
                <div className="text-xs font-bold uppercase">Pobrano z API</div>
                <div className="text-2xl font-extrabold mt-1">{runResult.totalFetched}</div>
              </div>
              <div className="p-3.5 bg-green-100 border border-green-600 rounded-lg">
                <div className="text-xs font-bold uppercase">Zapisano (&gt;0 pkt)</div>
                <div className="text-2xl font-extrabold mt-1">{runResult.savedCount}</div>
              </div>
              <div className="p-3.5 bg-emerald-50 border border-emerald-600 rounded-lg">
                <div className="text-xs font-bold uppercase">Nowe w bazie</div>
                <div className="text-2xl font-extrabold mt-1">
                  {runResult.newSavedCount ?? 0}
                </div>
              </div>
              <div className="p-3.5 bg-amber-50 border border-amber-500 rounded-lg">
                <div className="text-xs font-bold uppercase">Już w bazie / zakt.</div>
                <div className="text-2xl font-extrabold mt-1">
                  {runResult.existingUpdatedCount ?? 0}
                </div>
              </div>
              <div className="p-3.5 bg-red-100 border border-red-500 rounded-lg">
                <div className="text-xs font-bold uppercase">Wykluczone (Priorytet)</div>
                <div className="text-2xl font-extrabold mt-1">{runResult.excludedCount}</div>
              </div>
              <div className="p-3.5 bg-slate-100 border border-slate-400 rounded-lg">
                <div className="text-xs font-bold uppercase">Pominięto (0 pkt)</div>
                <div className="text-2xl font-extrabold mt-1">
                  {runResult.zeroScoreSkippedCount ?? 0}
                </div>
              </div>
            </div>
          )}

          {runResult.logs && runResult.logs.length > 0 && (
            <div className="space-y-1.5 text-xs">
              {runResult.logs.map((log, i) => (
                <div
                  key={i}
                  className={`flex items-center gap-2 p-2.5 rounded-lg border font-bold ${
                    log.success
                      ? 'bg-green-50 border-green-400 text-black'
                      : 'bg-red-50 border-red-400 text-black'
                  }`}
                >
                  {log.success ? (
                    <CheckCircle2 size={16} className="text-green-700 shrink-0" />
                  ) : (
                    <XCircle size={16} className="text-red-700 shrink-0" />
                  )}
                  <span>{log.sourceName}:</span>
                  <span className="font-normal">{log.message}</span>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* SEKCJA 1: ENDPOINTY */}
      <div className="bg-white p-6 rounded-xl border border-blue-200 shadow-xs space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-blue-100">
          <div className="flex items-center gap-2">
            <Globe size={20} className="text-blue-600" />
            <h3 className="text-lg font-bold text-black">
              1. Źródła danych (Endpointy) — zaznacz, z których pobierać
            </h3>
          </div>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => setSelectedEndpointIds(endpoints.map((e) => e.id))}
              className="px-3 py-1 text-xs font-bold bg-blue-50 border border-blue-300 rounded-lg hover:bg-blue-100 cursor-pointer"
            >
              Zaznacz wszystkie
            </button>
            <button
              type="button"
              onClick={() => setSelectedEndpointIds([])}
              className="px-3 py-1 text-xs font-bold bg-white border border-blue-300 rounded-lg hover:bg-blue-50 cursor-pointer"
            >
              Odznacz wszystkie
            </button>
          </div>
        </div>

        {endpoints.length === 0 ? (
          <p className="text-sm font-medium">
            {allEndpoints.length > 0
              ? 'Twoja rola nie ma przyznanego dostępu do żadnego endpointu.'
              : 'Brak zdefiniowanych endpointów w systemie.'}
          </p>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {endpoints.map((ep) => {
              const checked = selectedEndpointIds.includes(ep.id);
              return (
                <label
                  key={ep.id}
                  className={`flex items-start gap-3 p-4 rounded-xl border-2 cursor-pointer transition ${
                    checked
                      ? 'bg-blue-50/70 border-blue-600'
                      : 'bg-white border-blue-200 hover:bg-slate-50'
                  }`}
                >
                  <input
                    type="checkbox"
                    checked={checked}
                    onChange={() => toggleEndpoint(ep.id)}
                    className="w-5 h-5 mt-0.5 accent-blue-600 cursor-pointer"
                  />
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-bold text-sm text-black">{ep.name}</span>
                      <span
                        className={`px-2 py-0.5 rounded text-[11px] font-extrabold border ${
                          ep.isActive
                            ? 'bg-green-300 border-green-700 text-black'
                            : 'bg-red-300 border-red-700 text-black'
                        }`}
                      >
                        {ep.isActive ? 'AKTYWNY' : 'WYŁĄCZONY'}
                      </span>
                    </div>
                    <div className="text-xs font-mono text-black truncate mt-1">
                      [{ep.httpMethod}] {ep.url}
                    </div>
                  </div>
                </label>
              );
            })}
          </div>
        )}
      </div>

      {/* SEKCJA 2: KEYWORDSY — LISTA GOTOWCÓW ALBO ZAPYTANIE LOGICZNE */}
      <div className="bg-white p-6 rounded-xl border border-blue-200 shadow-xs space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3 pb-3 border-b border-blue-100">
          <div className="flex items-center gap-2">
            <KeyRound size={20} className="text-blue-600" />
            <div>
              <h3 className="text-lg font-bold text-black">
                2. Kategorie słów kluczowych (Keywordsy)
              </h3>
              <p className="text-xs font-semibold text-black">
                {useCategoryQuery
                  ? 'Buduj złożone zapytania logiczne łączące kategorie operatorami OR / AND (np. IT;OR AND Chmura;AND).'
                  : 'Kliknij przycisk OR / AND w prawym górnym rogu wybranej kategorii, aby ustawić warunek dopasowania słów.'}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="inline-flex rounded-lg border-2 border-blue-600 overflow-hidden">
              <button
                type="button"
                onClick={() => setUseCategoryQuery(false)}
                className={`inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-extrabold cursor-pointer transition ${
                  !useCategoryQuery
                    ? 'bg-blue-600 text-white'
                    : 'bg-white text-black hover:bg-blue-50'
                }`}
              >
                <ListChecks size={14} /> Lista kategorii
              </button>
              <button
                type="button"
                onClick={() => setUseCategoryQuery(true)}
                className={`inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-extrabold cursor-pointer transition ${
                  useCategoryQuery
                    ? 'bg-blue-600 text-white'
                    : 'bg-white text-black hover:bg-blue-50'
                }`}
              >
                <Code2 size={14} /> Zapytanie tekstowe
              </button>
            </div>

            {!useCategoryQuery && (
              <>
                <button
                  type="button"
                  onClick={() => setSelectedCategoryIds(categories.map((c) => c.id))}
                  className="px-3 py-1.5 text-xs font-bold bg-blue-50 border border-blue-300 rounded-lg hover:bg-blue-100 cursor-pointer"
                >
                  Zaznacz wszystkie
                </button>
                <button
                  type="button"
                  onClick={() => setSelectedCategoryIds([])}
                  className="px-3 py-1.5 text-xs font-bold bg-white border border-blue-300 rounded-lg hover:bg-blue-50 cursor-pointer"
                >
                  Odznacz wszystkie
                </button>
              </>
            )}
          </div>
        </div>

        {useCategoryQuery ? (
          <CategoryQueryEditor
            value={categoryQuery}
            onChange={setCategoryQuery}
            categories={categories}
          />
        ) : categories.length === 0 ? (
          <p className="text-sm font-medium">
            {allCategories.length > 0
              ? 'Twoja rola nie ma przyznanego dostępu do żadnej kategorii słów kluczowych.'
              : 'Brak zdefiniowanych kategorii słów kluczowych.'}
          </p>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {categories.map((cat) => {
              const checked = selectedCategoryIds.includes(cat.id);
              const parsedWords = parseKeywordsString(cat.keywords);
              const mode = categoryMatchModes[cat.id] || 'OR';

              return (
                <label
                  key={cat.id}
                  className={`flex items-start gap-3 p-4 rounded-xl border-2 cursor-pointer transition ${
                    checked
                      ? 'bg-blue-50/70 border-blue-600'
                      : 'bg-white border-blue-200 hover:bg-slate-50'
                  }`}
                >
                  <input
                    type="checkbox"
                    checked={checked}
                    onChange={() => toggleCategory(cat.id)}
                    className="w-5 h-5 mt-0.5 accent-blue-600 cursor-pointer"
                  />
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center justify-between gap-2">
                      <div className="font-extrabold text-sm text-black truncate">
                        {cat.name}
                      </div>

                      <button
                        type="button"
                        onClick={(e) => toggleCategoryMode(e, cat.id)}
                        title={
                          mode === 'AND'
                            ? 'AND: Wszystkie słowa z tej kategorii muszą wystąpić (kliknij, aby zmienić na OR)'
                            : 'OR: Wystarczy chociaż 1 słowo z tej kategorii (kliknij, aby zmienić na AND)'
                        }
                        className={`px-2.5 py-0.5 rounded-md text-[11px] font-extrabold border-2 transition cursor-pointer shrink-0 ${
                          mode === 'AND'
                            ? 'bg-purple-200 hover:bg-purple-300 border-purple-700 text-black'
                            : 'bg-blue-100 hover:bg-blue-200 border-blue-600 text-black'
                        }`}
                      >
                        {mode}
                      </button>
                    </div>

                    <div className="flex flex-wrap gap-1.5 mt-2">
                      {parsedWords.map((kw, idx) => {
                        const isExcludedWildcard = kw.isExcluded && kw.isWildcard;
                        return (
                          <span
                            key={idx}
                            title={
                              isExcludedWildcard
                                ? 'Wykluczone + Odmiana końcówek (WYKLUCZ*)'
                                : kw.isExcluded
                                ? 'Słowo wykluczające'
                                : kw.isWildcard
                                ? 'Odmiana końcówek (Wildcard *)'
                                : `Waga: ${kw.score} pkt`
                            }
                            className={`px-2.5 py-0.5 rounded text-xs font-extrabold border ${
                              isExcludedWildcard
                                ? 'bg-rose-900 border-rose-950 text-white'
                                : kw.isExcluded
                                ? 'bg-red-400 border-red-800 text-black'
                                : kw.isWildcard
                                ? 'bg-purple-300 border-purple-800 text-black'
                                : 'bg-white border-blue-300 text-black'
                            }`}
                          >
                            {isExcludedWildcard
                              ? `${kw.word} (WYKLUCZ*)`
                              : kw.isExcluded
                              ? `${kw.word} (WYKLUCZ)`
                              : `${kw.word}: ${kw.score}`}
                          </span>
                        );
                      })}
                    </div>
                  </div>
                </label>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}