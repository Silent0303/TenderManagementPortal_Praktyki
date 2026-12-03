import { useState, useEffect, useCallback } from 'react';
import { Layers, AlertCircle, X } from 'lucide-react';
import ConfirmModal from './ConfirmModal';
import AutomationProfileForm from './automation/AutomationProfileForm';
import AutomationProfilesTable from './automation/AutomationProfilesTable';
import { parseCategoryQuery } from './common/categoryQueryUtils';
import {
  EMPTY_PROFILE_FORM,
  parseCategoryModesMap,
  parseIdList,
} from './automation/automationUtils';
import {
  createProfile,
  deleteProfile,
  getProfiles,
  getSmtpAccounts,
  triggerProfile,
  updateProfile,
} from '../services/automationApi';
import { getSearchSources } from '../services/endpointsApi';
import { getKeywordCategories } from '../services/keywordsApi';
import { useSort } from '../hooks/useSort';
import { useConfirmDialog } from '../hooks/useConfirmDialog';
import { usePolling } from '../hooks/usePolling';

async function loadAutomationBundle() {
  const [profiles, smtpAccounts, endpoints, categories] = await Promise.all([
    getProfiles().catch(() => []),
    getSmtpAccounts().catch(() => []),
    getSearchSources().catch(() => []),
    getKeywordCategories().catch(() => []),
  ]);
  return { profiles, smtpAccounts, endpoints, categories };
}

export default function AutomationView() {
  const [profiles, setProfiles] = useState([]);
  const [endpoints, setEndpoints] = useState([]);
  const [categories, setCategories] = useState([]);
  const [smtpAccounts, setSmtpAccounts] = useState([]);
  const [loadingAction, setLoadingAction] = useState(false);

  const [editingProfileId, setEditingProfileId] = useState(null);
  const [profileForm, setProfileForm] = useState(EMPTY_PROFILE_FORM);
  const [formError, setFormError] = useState('');

  const { confirmDialog, openConfirm, closeConfirm } = useConfirmDialog();
  const { toggleSort, sortedItems: sortedProfiles } = useSort(profiles, {
    key: 'id',
    dir: 'asc',
  });

  const fetchAll = useCallback(async () => {
    try {
      const data = await loadAutomationBundle();
      setProfiles(data.profiles);
      setSmtpAccounts(data.smtpAccounts);
      setEndpoints(data.endpoints);
      setCategories(data.categories);
    } catch (err) {
      console.error('Błąd pobierania danych profili automatyzacji:', err);
    }
  }, []);

  const refreshProfilesQuietly = useCallback(async () => {
    try {
      const data = await getProfiles();
      setProfiles(data);
    } catch {
      // Ciche odświeżanie w tle co 10s
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    loadAutomationBundle()
      .then((data) => {
        if (cancelled) return;
        setProfiles(data.profiles);
        setSmtpAccounts(data.smtpAccounts);
        setEndpoints(data.endpoints);
        setCategories(data.categories);
      })
      .catch((err) => {
        console.error('Błąd pobierania danych profili automatyzacji:', err);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  usePolling(refreshProfilesQuietly, 10000);

  const resetProfileForm = () => {
    setEditingProfileId(null);
    setProfileForm(EMPTY_PROFILE_FORM);
  };

  const handleStartEditProfile = (p) => {
    setFormError('');
    setEditingProfileId(p.id);
    const isInterval = (p.scheduleType || '').toUpperCase() === 'INTERVAL';
    const allowedEp = new Set(endpoints.map((e) => e.id));
    const allowedCat = new Set(categories.map((c) => c.id));
    const allowedSmtp = new Set(smtpAccounts.map((s) => String(s.id)));
    const nextSmtpId =
      p.smtpAccountId && allowedSmtp.has(String(p.smtpAccountId))
        ? String(p.smtpAccountId)
        : '';

    setProfileForm({
      name: p.name || '',
      enabled: Boolean(p.enabled),
      notificationsEnabled: p.notificationsEnabled !== false,
      abortOnEndpointError: Boolean(p.abortOnEndpointError),
      scheduleType: isInterval ? 'INTERVAL' : 'SCHEDULE',
      cronTime: p.cronTime || '8:00',
      intervalMinutes: p.intervalMinutes || 60,
      selectedEndpointIds: parseIdList(p.endpointIds).filter((id) => allowedEp.has(id)),
      selectedCategoryIds: parseIdList(p.categoryIds).filter((id) => allowedCat.has(id)),
      categoryModes: parseCategoryModesMap(p.categoryIds, p.matchMode),
      useCategoryQuery: Boolean(p.useCategoryQuery),
      categoryQuery: p.categoryQuery || '',
      recipientEmails: p.recipientEmails || '',
      smtpAccountId: nextSmtpId,
    });
  };

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    setFormError('');
    const usingQuery = Boolean(profileForm.useCategoryQuery);
    if (!profileForm.name.trim() || profileForm.selectedEndpointIds.length === 0) {
      setFormError('Podaj nazwę profilu i zaznacz przynajmniej jeden endpoint.');
      return;
    }

    if (usingQuery) {
      const check = parseCategoryQuery(profileForm.categoryQuery, categories);
      if (!check.valid) {
        setFormError(check.error || 'Wpisz poprawne zapytanie kategorii.');
        return;
      }
    } else if (profileForm.selectedCategoryIds.length === 0) {
      setFormError('Zaznacz przynajmniej jedną kategorię słów kluczowych.');
      return;
    }

    const serializedCategories = profileForm.selectedCategoryIds
      .map((id) => `${id}:${profileForm.categoryModes[id] || 'OR'}`)
      .join(',');

    const hasSmtp = Boolean(profileForm.smtpAccountId);

    const payload = {
      name: profileForm.name.trim(),
      enabled: profileForm.enabled,
      scheduleType: profileForm.scheduleType,
      cronTime: profileForm.cronTime.trim() || '8:00',
      intervalMinutes: Math.max(1, Number(profileForm.intervalMinutes) || 60),
      matchMode: 'OR',
      endpointIds: profileForm.selectedEndpointIds.join(','),
      categoryIds: usingQuery ? '' : serializedCategories,
      useCategoryQuery: usingQuery,
      categoryQuery: usingQuery ? profileForm.categoryQuery.trim() : null,
      recipientEmails: hasSmtp ? profileForm.recipientEmails.trim() : '',
      smtpAccountId: hasSmtp ? Number(profileForm.smtpAccountId) : null,
      notificationsEnabled: profileForm.notificationsEnabled,
      abortOnEndpointError: Boolean(profileForm.abortOnEndpointError),
    };

    try {
      if (editingProfileId) {
        await updateProfile(editingProfileId, payload);
      } else {
        await createProfile(payload);
      }
      resetProfileForm();
      fetchAll();
    } catch (err) {
      setFormError(err?.response?.data?.message || 'Błąd zapisu profilu automatyzacji.');
      console.error('Błąd zapisu profilu:', err);
    }
  };

  const handleToggleProfileEnabled = async (profile) => {
    try {
      await updateProfile(profile.id, { ...profile, enabled: !profile.enabled });
      fetchAll();
    } catch (err) {
      console.error('Błąd zmiany statusu profilu:', err);
    }
  };

  const handleToggleProfileNotifications = async (profile) => {
    try {
      await updateProfile(profile.id, {
        ...profile,
        notificationsEnabled: profile.notificationsEnabled === false,
      });
      fetchAll();
    } catch (err) {
      console.error('Błąd zmiany ustawień powiadomień profilu:', err);
    }
  };

  const handleTriggerProfileNow = async (profile) => {
    setLoadingAction(true);
    let aborted = false;
    try {
      const res = await triggerProfile(profile.id);
      aborted = Boolean(res?.aborted);
      await fetchAll();
    } catch (err) {
      console.error('Błąd uruchamiania profilu:', err);
    } finally {
      window.dispatchEvent(new Event('notificationsUpdated'));
      if (!aborted) {
        window.dispatchEvent(new Event('reportsUpdated'));
      }
      setLoadingAction(false);
    }
  };

  const confirmDeleteProfile = (profile) => {
    openConfirm({
      title: 'Usuń profil automatyzacji',
      message: `Czy na pewno chcesz usunąć profil "${profile.name}"?`,
      onConfirm: async () => {
        await deleteProfile(profile.id);
        if (editingProfileId === profile.id) resetProfileForm();
        fetchAll();
      },
    });
  };

  return (
    <div className="space-y-6 text-black">
      {confirmDialog && (
        <ConfirmModal
          open={true}
          title={confirmDialog.title}
          message={confirmDialog.message}
          onConfirm={confirmDialog.onConfirm}
          onCancel={closeConfirm}
        />
      )}

      <div>
        <h2 className="text-2xl font-extrabold text-black">
          Automatyzacja — Profile Harmonogramu (Cron)
        </h2>
        <p className="text-sm font-medium text-black mt-1">
          Twórz dedykowane profile (np. dla firmy IT, budowlanej) z własnymi endpointami, kategoriami (OR/AND), harmonogramem i opcjonalnym kontem SMTP.
        </p>
      </div>

      <div className="bg-white p-6 rounded-xl border-2 border-blue-600 shadow-xs space-y-6">
        <div className="flex items-center justify-between border-b border-blue-100 pb-4">
          <div className="flex items-center gap-2.5">
            <Layers size={22} className="text-blue-600" />
            <div>
              <h3 className="text-lg font-extrabold text-black">
                Kreator i Obsługa Profili Automatyzacji (Cron)
              </h3>
              <p className="text-xs font-semibold text-black">
                Wybierz tryb harmonogramu, konto SMTP (lub Brak SMTP) oraz przypisz endpointy i kategorie.
              </p>
            </div>
          </div>

          {editingProfileId && (
            <button
              type="button"
              onClick={resetProfileForm}
              className="px-3.5 py-1.5 bg-white border border-blue-400 hover:bg-blue-50 rounded-lg text-xs font-bold cursor-pointer"
            >
              Anuluj edycję
            </button>
          )}
        </div>

        {formError && (
          <div className="p-3 bg-red-50 border border-red-500 rounded-xl text-xs font-bold text-black flex items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <AlertCircle size={15} className="text-red-600 shrink-0" />
              <span>{formError}</span>
            </div>
            <button
              type="button"
              onClick={() => setFormError('')}
              className="p-0.5 rounded hover:bg-red-100 cursor-pointer"
            >
              <X size={14} />
            </button>
          </div>
        )}

        <AutomationProfileForm
          profileForm={profileForm}
          setProfileForm={setProfileForm}
          editingProfileId={editingProfileId}
          endpoints={endpoints}
          categories={categories}
          smtpAccounts={smtpAccounts}
          onSubmit={handleSaveProfile}
        />

        <AutomationProfilesTable
          profiles={sortedProfiles}
          endpoints={endpoints}
          categories={categories}
          smtpAccounts={smtpAccounts}
          loadingAction={loadingAction}
          onToggleSort={toggleSort}
          onToggleEnabled={handleToggleProfileEnabled}
          onToggleNotifications={handleToggleProfileNotifications}
          onTriggerNow={handleTriggerProfileNow}
          onStartEdit={handleStartEditProfile}
          onConfirmDelete={confirmDeleteProfile}
        />
      </div>
    </div>
  );
}
