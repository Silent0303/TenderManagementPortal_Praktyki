import { Trash2, X } from 'lucide-react';

export default function ConfirmModal({
  open,
  title = 'Potwierdzenie usunięcia',
  message = 'Czy na pewno chcesz usunąć ten element?',
  confirmLabel = 'Usuń',
  onConfirm,
  onCancel,
}) {
  if (!open) return null;

  return (
    <div
      onClick={onCancel}
      className="fixed inset-0 bg-black/50 flex items-center justify-center p-4 z-50"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="bg-white rounded-2xl border-2 border-blue-600 max-w-md w-full p-6 shadow-xl space-y-5 text-black"
      >
        <div className="flex items-start justify-between gap-3 border-b border-blue-100 pb-3">
          <div className="flex items-center gap-2.5">
            <div className="p-2 bg-red-100 border border-red-400 rounded-xl">
              <Trash2 size={20} className="text-red-700" />
            </div>
            <h3 className="text-lg font-extrabold text-black">{title}</h3>
          </div>
          <button
            type="button"
            onClick={onCancel}
            className="p-1 rounded-lg border border-blue-200 hover:bg-blue-50 cursor-pointer"
          >
            <X size={18} />
          </button>
        </div>

        <p className="text-sm font-semibold text-black leading-relaxed">{message}</p>

        <div className="flex items-center justify-end gap-3 pt-2 border-t border-blue-100">
          <button
            type="button"
            onClick={onCancel}
            className="px-4 py-2 bg-white border border-blue-300 hover:bg-blue-50 text-black font-bold rounded-xl text-xs cursor-pointer"
          >
            Anuluj
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className="flex items-center gap-1.5 px-5 py-2 bg-red-500 hover:bg-red-600 border-2 border-red-800 text-white font-extrabold rounded-xl text-xs cursor-pointer"
          >
            <Trash2 size={14} />
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}