import { useState, useEffect, useMemo } from 'react';
import { Shield, Lock, X, Check, Users, Building2, User as UserIcon, Loader2 } from 'lucide-react';
import {
  getAdminRoles,
  getResourceGrants,
  updateResourceGrants,
} from '../services/rolesApi';
import { getGroupsHierarchy } from '../services/groupsApi';
import { getUsers } from '../services/usersApi';
import { loadMyPermissions } from '../rolesStore';

function flattenGroupsHierarchy(groups, depth = 0, out = []) {
  if (!Array.isArray(groups)) return out;
  for (const g of groups) {
    out.push({
      id: g.id,
      name: g.name,
      depth,
      membersCount: Array.isArray(g.members) ? g.members.length : 0,
    });
    if (Array.isArray(g.subgroups) && g.subgroups.length > 0) {
      flattenGroupsHierarchy(g.subgroups, depth + 1, out);
    }
  }
  return out;
}

export default function ResourceAccessModal(props) {
  if (!props.isOpen || props.resourceId === null || props.resourceId === undefined) return null;
  return (
    <ResourceAccessModalInner
      key={`${props.resourceType}:${props.resourceId}`}
      {...props}
    />
  );
}

function ResourceAccessModalInner({
  resourceType,
  resourceTypeLabel,
  resourceId,
  resourceName,
  usageHint,
  onClose,
  onSaved,
}) {
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [activeTab, setActiveTab] = useState('ROLES');
  const [userSearch, setUserSearch] = useState('');

  const [roles, setRoles] = useState([]);
  const [groups, setGroups] = useState([]);
  const [users, setUsers] = useState([]);

  const [allVisibleRoleIds, setAllVisibleRoleIds] = useState([]);
  const [selectedRoleIds, setSelectedRoleIds] = useState([]);
  const [selectedGroupIds, setSelectedGroupIds] = useState([]);
  const [selectedUserIds, setSelectedUserIds] = useState([]);

  useEffect(() => {
    let cancelled = false;
    Promise.all([
      getResourceGrants(resourceType, resourceId),
      getAdminRoles().catch(() => []),
      getGroupsHierarchy().catch(() => []),
      getUsers().catch(() => []),
    ])
      .then(([grantsData, rolesData, groupsData, usersData]) => {
        if (cancelled) return;
        setRoles(Array.isArray(rolesData) ? rolesData : []);
        setGroups(flattenGroupsHierarchy(groupsData));
        setUsers(Array.isArray(usersData) ? usersData : []);
        setAllVisibleRoleIds(grantsData?.allVisibleRoleIds || []);
        setSelectedRoleIds(grantsData?.roleIds || []);
        setSelectedGroupIds(grantsData?.groupIds || []);
        setSelectedUserIds(grantsData?.userIds || []);
      })
      .catch((err) => {
        if (!cancelled) {
          setError(err?.response?.data?.message || 'Nie udało się pobrać ustawień dostępu.');
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [resourceType, resourceId]);

  const toggleId = (setter, id) => {
    setter((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const filteredUsers = useMemo(() => {
    const q = userSearch.trim().toLowerCase();
    if (!q) return users;
    return users.filter(
      (u) =>
        (u.username || '').toLowerCase().includes(q) ||
        (u.email || '').toLowerCase().includes(q) ||
        (u.appRoleName || '').toLowerCase().includes(q)
    );
  }, [users, userSearch]);

  const handleSave = async () => {
    setSaving(true);
    setError('');
    try {
      await updateResourceGrants(resourceType, resourceId, {
        roleIds: selectedRoleIds,
        groupIds: selectedGroupIds,
        userIds: selectedUserIds,
      });
      await loadMyPermissions().catch(() => null);
      if (onSaved) onSaved();
      onClose();
    } catch (err) {
      setError(err?.response?.data?.message || 'Nie udało się zapisać dostępu do zasobu.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div
      onClick={onClose}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 p-4"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="bg-white border-2 border-blue-600 rounded-2xl shadow-2xl w-full max-w-2xl overflow-hidden text-black flex flex-col max-h-[85vh]"
      >
        {/* Nagłówek */}
        <div className="px-5 py-4 bg-blue-600 text-white flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <Shield size={20} className="shrink-0" />
            <div className="min-w-0">
              <h3 className="text-base font-extrabold truncate">
                Widoczność i dostęp: {resourceName}
              </h3>
              <p className="text-xs text-blue-100 font-semibold truncate">
                {resourceTypeLabel} #{resourceId}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg hover:bg-white/20 cursor-pointer shrink-0"
            aria-label="Zamknij"
          >
            <X size={18} />
          </button>
        </div>

        {/* Zakładki: Role / Grupy / Użytkownicy */}
        <div className="px-5 pt-4 pb-2 border-b border-blue-100 flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setActiveTab('ROLES')}
            className={`inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg text-xs font-extrabold border cursor-pointer transition ${
              activeTab === 'ROLES'
                ? 'bg-blue-600 text-white border-blue-700'
                : 'bg-white text-black border-blue-300 hover:bg-blue-50'
            }`}
          >
            <Shield size={13} /> Role ({selectedRoleIds.length})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('GROUPS')}
            className={`inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg text-xs font-extrabold border cursor-pointer transition ${
              activeTab === 'GROUPS'
                ? 'bg-blue-600 text-white border-blue-700'
                : 'bg-white text-black border-blue-300 hover:bg-blue-50'
            }`}
          >
            <Building2 size={13} /> Grupy ({selectedGroupIds.length})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('USERS')}
            className={`inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg text-xs font-extrabold border cursor-pointer transition ${
              activeTab === 'USERS'
                ? 'bg-blue-600 text-white border-blue-700'
                : 'bg-white text-black border-blue-300 hover:bg-blue-50'
            }`}
          >
            <Users size={13} /> Użytkownicy ({selectedUserIds.length})
          </button>
        </div>

        {/* Treść */}
        <div className="p-5 space-y-4 overflow-y-auto flex-1">
          {usageHint && (
            <div className="p-3 rounded-xl bg-blue-50 border border-blue-200 text-xs font-semibold text-black leading-relaxed">
              {usageHint} Widoczność jest sumą uprawnień z roli, przypisanych grup oraz bezpośredniego nadania użytkownikowi.
            </div>
          )}

          {error && (
            <div className="p-3 rounded-xl bg-red-50 border-2 border-red-600 text-xs font-extrabold text-black">
              {error}
            </div>
          )}

          {loading ? (
            <div className="py-10 flex items-center justify-center gap-2 text-xs font-bold">
              <Loader2 size={16} className="animate-spin text-blue-600" />
              Wczytywanie uprawnień z serwera...
            </div>
          ) : activeTab === 'ROLES' ? (
            <div className="space-y-2">
              {roles.map((r) => {
                const isAllVisible = allVisibleRoleIds.includes(r.id);
                const checked = isAllVisible || selectedRoleIds.includes(r.id);
                return (
                  <label
                    key={r.id}
                    className={`flex items-center justify-between gap-3 px-3.5 py-2.5 rounded-xl border transition ${
                      isAllVisible
                        ? 'border-green-400 bg-green-50/50 cursor-not-allowed'
                        : checked
                        ? 'border-blue-600 bg-blue-50/60 cursor-pointer'
                        : 'border-blue-200 bg-slate-50 hover:bg-blue-50/40 cursor-pointer'
                    }`}
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      <input
                        type="checkbox"
                        disabled={isAllVisible}
                        checked={checked}
                        onChange={() => toggleId(setSelectedRoleIds, r.id)}
                        className="w-4 h-4 accent-blue-600 shrink-0"
                      />
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5">
                          <span className="font-extrabold text-sm text-black truncate">
                            {r.name}
                          </span>
                          {r.isSystem && (
                            <span className="px-1.5 py-0.5 rounded text-[10px] font-bold bg-slate-200 text-black">
                              Systemowa
                            </span>
                          )}
                        </div>
                        {r.description && (
                          <div className="text-[11px] font-medium text-slate-600 truncate">
                            {r.description}
                          </div>
                        )}
                      </div>
                    </div>

                    {isAllVisible ? (
                      <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-md bg-green-200 border border-green-700 text-[11px] font-extrabold text-black shrink-0">
                        <Lock size={11} /> Wszystkie widoczne
                      </span>
                    ) : (
                      <span
                        className={`px-2.5 py-0.5 rounded-md text-[11px] font-extrabold border shrink-0 ${
                          checked
                            ? 'bg-green-300 border-green-800 text-black'
                            : 'bg-white border-slate-300 text-slate-600'
                        }`}
                      >
                        {checked ? 'Przypisano' : 'Brak'}
                      </span>
                    )}
                  </label>
                );
              })}
            </div>
          ) : activeTab === 'GROUPS' ? (
            <div className="space-y-2">
              {groups.length === 0 ? (
                <p className="text-xs font-semibold text-slate-600 text-center py-6">
                  Brak utworzonych grup. Możesz je dodać w zakładce Grupy.
                </p>
              ) : (
                groups.map((g) => {
                  const checked = selectedGroupIds.includes(g.id);
                  return (
                    <label
                      key={g.id}
                      style={{ marginLeft: `${g.depth * 20}px` }}
                      className={`flex items-center justify-between gap-3 px-3.5 py-2.5 rounded-xl border cursor-pointer transition ${
                        checked
                          ? 'border-blue-600 bg-blue-50/60'
                          : 'border-blue-200 bg-slate-50 hover:bg-blue-50/40'
                      }`}
                    >
                      <div className="flex items-center gap-2.5 min-w-0">
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() => toggleId(setSelectedGroupIds, g.id)}
                          className="w-4 h-4 accent-blue-600 shrink-0"
                        />
                        <Building2 size={14} className="text-blue-600 shrink-0" />
                        <span className="font-extrabold text-sm text-black truncate">{g.name}</span>
                        <span className="text-[11px] font-semibold text-slate-600">
                          ({g.membersCount} os.)
                        </span>
                      </div>
                      <span
                        className={`px-2.5 py-0.5 rounded-md text-[11px] font-extrabold border shrink-0 ${
                          checked
                            ? 'bg-green-300 border-green-800 text-black'
                            : 'bg-white border-slate-300 text-slate-600'
                        }`}
                      >
                        {checked ? 'Przypisano' : 'Brak'}
                      </span>
                    </label>
                  );
                })
              )}
            </div>
          ) : (
            <div className="space-y-3">
              <input
                type="text"
                value={userSearch}
                onChange={(e) => setUserSearch(e.target.value)}
                placeholder="Szukaj użytkownika po loginie, emailu lub roli..."
                className="w-full px-3 py-2 border border-blue-300 rounded-lg bg-white text-xs font-semibold text-black"
              />
              <div className="space-y-2">
                {filteredUsers.map((u) => {
                  const isUserAdmin = u.role === 'ROLE_ADMIN';
                  const checked = isUserAdmin || selectedUserIds.includes(u.id);
                  return (
                    <label
                      key={u.id}
                      className={`flex items-center justify-between gap-3 px-3.5 py-2.5 rounded-xl border transition ${
                        isUserAdmin
                          ? 'border-green-400 bg-green-50/50 cursor-not-allowed'
                          : checked
                          ? 'border-blue-600 bg-blue-50/60 cursor-pointer'
                          : 'border-blue-200 bg-slate-50 hover:bg-blue-50/40 cursor-pointer'
                      }`}
                    >
                      <div className="flex items-center gap-2.5 min-w-0">
                        <input
                          type="checkbox"
                          disabled={isUserAdmin}
                          checked={checked}
                          onChange={() => toggleId(setSelectedUserIds, u.id)}
                          className="w-4 h-4 accent-blue-600 shrink-0"
                        />
                        <UserIcon size={14} className="text-blue-600 shrink-0" />
                        <div className="min-w-0">
                          <div className="font-extrabold text-xs text-black truncate">
                            {u.username}{' '}
                            <span className="font-normal text-slate-600">({u.email})</span>
                          </div>
                          <div className="text-[11px] font-semibold text-blue-800">
                            Rola: {u.appRoleName || u.role}
                          </div>
                        </div>
                      </div>
                      {isUserAdmin ? (
                        <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded bg-green-200 border border-green-700 text-[10px] font-extrabold shrink-0">
                          <Lock size={11} /> ADMIN
                        </span>
                      ) : (
                        <span
                          className={`px-2.5 py-0.5 rounded-md text-[11px] font-extrabold border shrink-0 ${
                            checked
                              ? 'bg-green-300 border-green-800 text-black'
                              : 'bg-white border-slate-300 text-slate-600'
                          }`}
                        >
                          {checked ? 'Przypisano' : 'Brak'}
                        </span>
                      )}
                    </label>
                  );
                })}
              </div>
            </div>
          )}
        </div>

        {/* Stopka */}
        <div className="px-5 py-3.5 bg-slate-50 border-t border-blue-100 flex items-center justify-end gap-2">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 bg-white border border-blue-300 hover:bg-blue-50 text-black font-bold rounded-lg text-xs cursor-pointer"
          >
            Anuluj
          </button>
          <button
            type="button"
            disabled={loading || saving}
            onClick={handleSave}
            className="inline-flex items-center gap-1.5 px-4 py-2 bg-blue-600 hover:bg-blue-700 disabled:opacity-50 text-white font-extrabold rounded-lg text-xs cursor-pointer"
          >
            {saving ? <Loader2 size={14} className="animate-spin" /> : <Check size={14} />}
            {saving ? 'Zapisywanie...' : 'Zapisz dostęp'}
          </button>
        </div>
      </div>
    </div>
  );
}
