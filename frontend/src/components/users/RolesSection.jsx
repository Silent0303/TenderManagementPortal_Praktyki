import { useState } from 'react';
import {
  ArrowUpDown,
  Lock,
  Pencil,
  Plus,
  Save,
  Shield,
  Trash2,
  X,
  Eye,
  CheckSquare,
} from 'lucide-react';
import { RESOURCE_META, createEmptyRolePermissions } from '../../rolesStore';

function createEmptyResourceGrants() {
  return {
    ENDPOINT: [],
    KEYWORD_CATEGORY: [],
    SMTP_ACCOUNT: [],
    AI_CONFIG: [],
  };
}

function summarizeResourcePerms(permsSection, isAllVisible, grantCount) {
  if (!permsSection) return 'Brak';
  const tags = [];
  if (permsSection.use) tags.push('Uż');
  if (permsSection.view || permsSection.manage) tags.push('Podgl');
  if (permsSection.manage) tags.push('Zarz');
  const vis = isAllVisible ? 'wszystkie' : `${grantCount} szt.`;
  return tags.length > 0 ? `${tags.join('/')} (${vis})` : `Brak (${vis})`;
}

export default function RolesSection({
  roles,
  resourcesCatalog,
  savingRole,
  roleError,
  onClearRoleError,
  onSaveRole,
  onToggleRoleSort,
  onConfirmDeleteRole,
}) {
  const [editingRoleId, setEditingRoleId] = useState(null);
  const [editingIsSystem, setEditingIsSystem] = useState(false);
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [permissions, setPermissions] = useState(() => createEmptyRolePermissions());
  const [resourceGrants, setResourceGrants] = useState(() => createEmptyResourceGrants());

  const resetForm = () => {
    setEditingRoleId(null);
    setEditingIsSystem(false);
    setName('');
    setDescription('');
    setPermissions(createEmptyRolePermissions());
    setResourceGrants(createEmptyResourceGrants());
  };

  const handleStartEdit = (role) => {
    if (onClearRoleError) onClearRoleError();
    setEditingRoleId(role.id);
    setEditingIsSystem(Boolean(role.isSystem));
    setName(role.name || '');
    setDescription(role.description || '');
    const base = createEmptyRolePermissions();
    const normSection = (src, fallback) => {
      const manage = Boolean(src?.manage);
      const view = Boolean(src?.view) || manage;
      return {
        use: src?.use !== undefined ? Boolean(src.use) : fallback.use,
        view,
        manage,
        allVisible: Boolean(src?.allVisible),
      };
    };
    setPermissions({
      ENDPOINTS: normSection(role.permissions?.ENDPOINTS, base.ENDPOINTS),
      KEYWORDS: normSection(role.permissions?.KEYWORDS, base.KEYWORDS),
      SMTP: normSection(role.permissions?.SMTP, base.SMTP),
      AI_CONFIGS: normSection(role.permissions?.AI_CONFIGS, base.AI_CONFIGS),
    });
    const baseGrants = createEmptyResourceGrants();
    setResourceGrants({
      ENDPOINT: [...(role.resourceGrants?.ENDPOINT || baseGrants.ENDPOINT)],
      KEYWORD_CATEGORY: [...(role.resourceGrants?.KEYWORD_CATEGORY || baseGrants.KEYWORD_CATEGORY)],
      SMTP_ACCOUNT: [...(role.resourceGrants?.SMTP_ACCOUNT || baseGrants.SMTP_ACCOUNT)],
      AI_CONFIG: [...(role.resourceGrants?.AI_CONFIG || baseGrants.AI_CONFIG)],
    });
  };

  const togglePermFlag = (permKey, flagKey) => {
    setPermissions((prev) => {
      const curr = prev[permKey] || {};
      const nextVal = !curr[flagKey];
      const nextSection = { ...curr, [flagKey]: nextVal };
      if (flagKey === 'manage' && nextVal) {
        nextSection.view = true;
      } else if (flagKey === 'view' && !nextVal) {
        nextSection.manage = false;
      }
      return {
        ...prev,
        [permKey]: nextSection,
      };
    });
  };

  const toggleResourceGrant = (resourceType, resourceId) => {
    setResourceGrants((prev) => {
      const curr = prev[resourceType] || [];
      const next = curr.includes(resourceId)
        ? curr.filter((id) => id !== resourceId)
        : [...curr, resourceId];
      return { ...prev, [resourceType]: next };
    });
  };

  const setAllResourceGrants = (resourceType, ids) => {
    setResourceGrants((prev) => ({ ...prev, [resourceType]: ids }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!name.trim()) return;
    const ok = await onSaveRole(editingRoleId, {
      name: name.trim(),
      description: description.trim() || null,
      permissions,
      resourceGrants,
    });
    if (ok) {
      resetForm();
    }
  };

  return (
    <div className="space-y-5 pt-6 border-t-2 border-blue-200">
      <div className="flex items-center gap-2">
        <Shield size={24} className="text-blue-600" />
        <div>
          <h2 className="text-2xl font-bold text-black">
            Role, Uprawnienia i Widoczność Zasobów (RBAC)
          </h2>
          <p className="text-xs font-medium text-black">
            Dostęp do zasobów (Endpointy, Słowa kluczowe, SMTP, Integracje AI) opiera się wyłącznie na przypisanej roli. Zaznaczenie „Zarządzanie” automatycznie włącza „Podgląd zakładki”. Rola systemowa{' '}
            <b>Administrator</b> zawsze zachowuje pełny dostęp.
          </p>
        </div>
      </div>

      {roleError && (
        <div className="p-3 bg-red-50 border-2 border-red-600 rounded-xl text-xs font-extrabold text-black flex items-center justify-between gap-2">
          <span>{roleError}</span>
          {onClearRoleError && (
            <button
              type="button"
              onClick={onClearRoleError}
              className="p-1 rounded hover:bg-red-100 cursor-pointer"
            >
              <X size={14} />
            </button>
          )}
        </div>
      )}

      {/* Formularz tworzenia / edycji roli */}
      <form
        onSubmit={handleSubmit}
        className="bg-white p-5 rounded-xl border-2 border-blue-600 space-y-5 shadow-xs"
      >
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-blue-100 pb-3">
          <h3 className="text-sm font-extrabold uppercase tracking-wide text-black">
            {editingRoleId ? `Edycja roli: ${name}` : 'Nowa rola'}
          </h3>
          {editingRoleId && (
            <button
              type="button"
              onClick={resetForm}
              className="inline-flex items-center gap-1 px-3 py-1 bg-white border border-blue-300 hover:bg-blue-50 rounded-lg text-xs font-bold cursor-pointer"
            >
              <X size={13} /> Anuluj edycję
            </button>
          )}
        </div>

        <div className="grid grid-cols-1 md:grid-cols-12 gap-3 items-end">
          <div className="md:col-span-4">
            <label className="block text-xs font-bold uppercase mb-1">Nazwa roli *</label>
            <input
              type="text"
              required
              disabled={editingIsSystem}
              maxLength={100}
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="np. Analityk, Manager, Edytor słów"
              className="w-full px-3 py-2 border border-blue-300 rounded-lg text-black font-semibold disabled:bg-slate-100 disabled:text-slate-600"
            />
          </div>

          <div className="md:col-span-5">
            <label className="block text-xs font-bold uppercase mb-1">Opis roli (opcjonalnie)</label>
            <input
              type="text"
              maxLength={500}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Krótki opis przeznaczenia tej roli..."
              className="w-full px-3 py-2 border border-blue-300 rounded-lg text-black text-sm"
            />
          </div>

          <div className="md:col-span-3">
            <button
              type="submit"
              disabled={savingRole}
              className="w-full flex items-center justify-center gap-1.5 py-2.5 px-4 bg-blue-600 hover:bg-blue-700 disabled:opacity-50 text-white font-extrabold rounded-lg text-xs cursor-pointer"
            >
              {editingRoleId ? <Save size={15} /> : <Plus size={15} />}
              {savingRole
                ? 'Zapisywanie...'
                : editingRoleId
                ? 'Zapisz zmiany roli'
                : 'Utwórz rolę'}
            </button>
          </div>
        </div>

        {/* Matryca 4 zasobów (3 przełączniki + allVisible) */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          {RESOURCE_META.map((meta) => {
            const section = permissions[meta.permKey] || {};
            const catalogItems = resourcesCatalog?.[meta.catalogKey] || [];
            const selectedIds = resourceGrants[meta.type] || [];

            return (
              <div
                key={meta.type}
                className="p-4 rounded-xl border border-blue-200 bg-slate-50/70 space-y-3"
              >
                <div className="flex flex-wrap items-center justify-between gap-2 border-b border-blue-200 pb-2">
                  <span className="font-extrabold text-sm text-black">{meta.label}</span>
                  <label className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-white border border-blue-400 text-xs font-extrabold cursor-pointer select-none">
                    <input
                      type="checkbox"
                      checked={Boolean(section.allVisible)}
                      onChange={() => togglePermFlag(meta.permKey, 'allVisible')}
                      className="w-3.5 h-3.5 accent-blue-600 cursor-pointer"
                    />
                    <Eye size={13} className="text-blue-600" />
                    Wszystkie widoczne
                  </label>
                </div>

                {/* 3 przełączniki uprawnień */}
                <div className="flex flex-wrap gap-2">
                  {meta.actions.map((act) => {
                    const checked = Boolean(section[act.key]);
                    return (
                      <label
                        key={act.key}
                        title={act.hint}
                        className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-bold border cursor-pointer select-none transition ${
                          checked
                            ? 'bg-blue-100 border-blue-600 text-black'
                            : 'bg-white border-slate-300 text-slate-700 hover:bg-blue-50'
                        }`}
                      >
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() => togglePermFlag(meta.permKey, act.key)}
                          className="w-3.5 h-3.5 accent-blue-600 cursor-pointer"
                        />
                        {act.label}
                      </label>
                    );
                  })}
                </div>

                {/* Widoczność konkretnych obiektów */}
                {section.allVisible ? (
                  <div className="px-3 py-2 rounded-lg bg-green-50 border border-green-400 text-[11px] font-bold text-black">
                    Rola widzi wszystkie istniejące oraz nowo dodane zasoby z kategorii „{meta.label}”.
                  </div>
                ) : (
                  <div className="space-y-1.5">
                    <div className="flex items-center justify-between gap-2 text-[11px] font-extrabold text-slate-700">
                      <span className="inline-flex items-center gap-1">
                        <CheckSquare size={12} className="text-blue-600" />
                        Widoczne pozycje dla roli ({selectedIds.length} / {catalogItems.length})
                      </span>
                      {catalogItems.length > 0 && (
                        <div className="flex items-center gap-2">
                          <button
                            type="button"
                            onClick={() =>
                              setAllResourceGrants(
                                meta.type,
                                catalogItems.map((c) => c.id)
                              )
                            }
                            className="text-blue-700 hover:underline cursor-pointer"
                          >
                            Wszystkie
                          </button>
                          <button
                            type="button"
                            onClick={() => setAllResourceGrants(meta.type, [])}
                            className="text-slate-600 hover:underline cursor-pointer"
                          >
                            Wyczyść
                          </button>
                        </div>
                      )}
                    </div>

                    {catalogItems.length === 0 ? (
                      <div className="text-[11px] font-medium text-slate-500 italic">
                        Brak zapisanych pozycji w bazie.
                      </div>
                    ) : (
                      <div className="max-h-32 overflow-y-auto p-2 bg-white rounded-lg border border-blue-200 flex flex-wrap gap-1.5">
                        {catalogItems.map((item) => {
                          const selected = selectedIds.includes(item.id);
                          return (
                            <label
                              key={item.id}
                              className={`inline-flex items-center gap-1.5 px-2 py-0.5 rounded border text-[11px] font-bold cursor-pointer select-none ${
                                selected
                                  ? 'bg-emerald-100 border-emerald-600 text-black'
                                  : 'bg-slate-50 border-slate-300 text-slate-700 hover:bg-blue-50'
                              }`}
                            >
                              <input
                                type="checkbox"
                                checked={selected}
                                onChange={() => toggleResourceGrant(meta.type, item.id)}
                                className="w-3 h-3 accent-blue-600 cursor-pointer"
                              />
                              <span className="truncate max-w-[180px]">{item.name}</span>
                            </label>
                          );
                        })}
                      </div>
                    )}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </form>

      {/* Tabela ról */}
      <div className="bg-white rounded-xl border border-blue-200 overflow-hidden shadow-xs">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-sm">
            <thead>
              <tr className="bg-blue-600 text-white select-none">
                <th
                  onClick={() => onToggleRoleSort('name')}
                  className="p-3.5 font-bold cursor-pointer hover:bg-blue-700"
                >
                  <div className="inline-flex items-center gap-1">
                    Nazwa roli <ArrowUpDown size={14} />
                  </div>
                </th>
                <th className="p-3.5 font-bold text-center w-24">Użytkownicy</th>
                <th className="p-3.5 font-bold">Uprawnienia i widoczność</th>
                <th className="p-3.5 font-bold text-right w-44">Akcje</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-blue-100">
              {roles.map((r) => {
                const isAdminSystem = r.isSystem && r.name?.toLowerCase() === 'administrator';
                return (
                  <tr
                    key={r.id}
                    className={`hover:bg-blue-50/50 ${
                      editingRoleId === r.id ? 'bg-blue-50/80' : ''
                    }`}
                  >
                    <td className="p-3.5 align-top">
                      <div className="flex items-center gap-1.5">
                        <span className="font-extrabold text-black">{r.name}</span>
                        {r.isSystem && (
                          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[10px] font-extrabold bg-slate-200 text-black">
                            {isAdminSystem && <Lock size={10} />} Systemowa
                          </span>
                        )}
                      </div>
                      {r.description && (
                        <div className="text-xs text-slate-600 mt-0.5">{r.description}</div>
                      )}
                    </td>
                    <td className="p-3.5 text-center font-mono font-extrabold align-top">
                      {r.assignedUsersCount ?? 0}
                    </td>
                    <td className="p-3.5 align-top">
                      <div className="flex flex-wrap gap-1.5">
                        {RESOURCE_META.map((meta) => {
                          const sec = r.permissions?.[meta.permKey];
                          const grantCnt = (r.resourceGrants?.[meta.type] || []).length;
                          return (
                            <span
                              key={meta.type}
                              className="px-2 py-1 rounded-lg bg-slate-100 border border-blue-200 text-[11px] font-bold text-black"
                            >
                              <b>{meta.label}:</b>{' '}
                              {summarizeResourcePerms(sec, Boolean(sec?.allVisible), grantCnt)}
                            </span>
                          );
                        })}
                      </div>
                    </td>
                    <td className="p-3.5 text-right whitespace-nowrap align-top">
                      <div className="flex items-center justify-end gap-2">
                        {!isAdminSystem ? (
                          <button
                            type="button"
                            onClick={() => handleStartEdit(r)}
                            className="inline-flex items-center gap-1 px-3 py-1.5 bg-white border border-blue-400 hover:bg-blue-50 text-black rounded-lg font-bold text-xs cursor-pointer"
                          >
                            <Pencil size={13} /> Edytuj
                          </button>
                        ) : (
                          <span className="text-[11px] font-bold text-slate-500">
                            Pełny dostęp
                          </span>
                        )}
                        {!r.isSystem && (
                          <button
                            type="button"
                            onClick={() => onConfirmDeleteRole(r)}
                            className="inline-flex items-center gap-1 px-3 py-1.5 bg-white border border-red-400 hover:bg-red-50 text-black rounded-lg font-bold text-xs cursor-pointer"
                          >
                            <Trash2 size={13} /> Usuń
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
