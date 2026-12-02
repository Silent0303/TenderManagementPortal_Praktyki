import { X } from 'lucide-react';

export default function ObservedCheckResultBanner({ checkResult, onClose }) {
  if (!checkResult) return null;

  const skippedExpired = Number(checkResult.skippedExpiredCount ?? 0);
  const checkedCount = Number(checkResult.observedTendersCount ?? 0);
  const updatesFound = Number(checkResult.updatesFound ?? 0);
  const checkedEndpoints = Number(checkResult.checkedEndpoints ?? 0);

  let headline;
  if (checkResult.error) {
    headline = `Błąd sprawdzania: ${checkResult.error}`;
  } else if (checkResult.singleTenderTitle) {
    headline =
      updatesFound > 0
        ? `Wykryto ${updatesFound} nowych aktualizacji dla przetargu „${checkResult.singleTenderTitle}”.`
        : `Sprawdzono przetarg „${checkResult.singleTenderTitle}” — brak nowych aktualizacji.`;
  } else if (checkedCount === 0 && skippedExpired > 0) {
    headline = `Pominięto ${skippedExpired} obserwowanych przetargów jako po terminie (>24h) — brak aktywnych pozycji do sprawdzenia. Zaznacz „Uwzględnij po terminie” lub sprawdź wybraną kartę ręcznie.`;
  } else {
    const skippedPart =
      skippedExpired > 0 ? ` • Pominięto po terminie (>24h): ${skippedExpired}` : '';
    headline =
      updatesFound > 0
        ? `Wykryto ${updatesFound} nowych aktualizacji (sprawdzono ${checkedCount} przetargów w ${checkedEndpoints} źródłach${skippedPart}).`
        : `Brak nowych aktualizacji (sprawdzono ${checkedCount} przetargów w ${checkedEndpoints} źródłach${skippedPart}).`;
  }

  return (
    <div
      className={`p-4 rounded-xl border-2 space-y-2 ${
        checkResult.error
          ? 'bg-red-50 border-red-600'
          : updatesFound > 0
          ? 'bg-amber-50 border-amber-600'
          : 'bg-green-50 border-green-700'
      }`}
    >
      <div className="flex items-center justify-between gap-2">
        <div className="font-extrabold text-sm">{headline}</div>
        <button
          type="button"
          onClick={onClose}
          className="p-1 rounded hover:bg-black/10 cursor-pointer shrink-0"
        >
          <X size={16} />
        </button>
      </div>
      {checkResult.logs && checkResult.logs.length > 0 && (
        <div className="text-xs font-mono space-y-0.5 pt-1 border-t border-black/10">
          {checkResult.logs.map((l, idx) => (
            <div key={idx} className={l.success ? 'text-black' : 'text-red-800 font-bold'}>
              [{l.success ? 'OK' : 'BŁĄD'}] {l.sourceName}: {l.message}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
