import { useState, useEffect, useCallback } from 'react';
import ConfirmModal from './ConfirmModal';
import UserCreateForm from './users/UserCreateForm';
import UsersTable from './users/UsersTable';
import RolesSection from './users/RolesSection';
import { loadMyPermissions } from '../rolesStore';
import { createUser, deleteUser, getUsers, updateUser } from '../services/usersApi';
import {
  createAdminRole,
  deleteAdminRole,
  getAdminRoles,
  getResourcesCatalog,
  updateAdminRole,
} from '../services/rolesApi';
import { useSort } from '../hooks/useSort';
import { useConfirmDialog } from '../hooks/useConfirmDialog';

const getUserSortValue = (u, key) =>
  key === 'role' ? (u.appRoleName || u.role || '') : (u[key] ?? '');

export default function UsersView() {
  const currentUsername = (localStorage.getItem('username') || '').toLowerCase();

  const [users, setUsers] = useState([]);
  const [roles, setRoles] = useState([]);
  const [resourcesCatalog, setResourcesCatalog] = useState({
    endpoints: [],
    keywords: [],
    smtp: [],
    aiConfigs: [],
  });
  const [userError, setUserError] = useState('');
  const [roleError, setRoleError] = useState('');
  const [savingRole, setSavingRole] = useState(false);

  const [newUser, setNewUser] = useState({
    username: '',
    email: '',
    password: '',
    appRoleId: '',
    aiDailyAnalysisLimit: '',
    aiMonthlyTokenLimit: '',
  });
  const [editingUserId, setEditingUserId] = useState(null);
  const [editUserForm, setEditUserForm] = useState({});

  const { confirmDialog, openConfirm, closeConfirm } = useConfirmDialog();
  const { toggleSort: toggleUserSort, sortedItems: sortedUsers } = useSort(
    users,
    { key: 'id', dir: 'asc' },
    getUserSortValue
  );
  const { toggleSort: toggleRoleSort, sortedItems: sortedRoles } = useSort(roles, {
    key: 'id',
    dir: 'asc',
  });

  const resolveDefaultUserRoleId = useCallback((rolesList) => {
    if (!Array.isArray(rolesList) || rolesList.length === 0) return '';
    const userRole =
      rolesList.find((r) => r.isSystem && r.name?.toLowerCase() !== 'administrator') ||
      rolesList[0];
    return userRole ? String(userRole.id) : '';
  }, []);

  const refreshAll = useCallback(async () => {
    try {
      const [usersData, rolesData, catalogData] = await Promise.all([
        getUsers(),
        getAdminRoles(),
        getResourcesCatalog().catch(() => ({ endpoints: [], keywords: [], smtp: [], aiConfigs: [] })),
      ]);
      setUsers(usersData);
      setRoles(rolesData);
      setResourcesCatalog(catalogData);
    } catch (err) {
      console.error('Błąd pobierania danych użytkowników i ról:', err);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    Promise.all([
      getUsers(),
      getAdminRoles(),
      getResourcesCatalog().catch(() => ({ endpoints: [], keywords: [], smtp: [], aiConfigs: [] })),
    ])
      .then(([usersData, rolesData, catalogData]) => {
        if (cancelled) return;
        setUsers(usersData);
        setRoles(rolesData);
        setResourcesCatalog(catalogData);
        setNewUser((prev) => ({
          ...prev,
          appRoleId: prev.appRoleId || resolveDefaultUserRoleId(rolesData),
        }));
      })
      .catch((err) => {
        console.error('Błąd pobierania użytkowników i ról:', err);
      });
    return () => {
      cancelled = true;
    };
  }, [resolveDefaultUserRoleId]);

  const isProtectedAdminUser = (u) => {
    if (!u?.username) return false;
    const uname = u.username.toLowerCase();
    return uname === 'admin' || uname === currentUsername;
  };

  const handleSaveRole = async (editingRoleId, payload) => {
    setSavingRole(true);
    setRoleError('');
    try {
      if (editingRoleId) {
        await updateAdminRole(editingRoleId, payload);
      } else {
        await createAdminRole(payload);
      }
      await Promise.all([refreshAll(), loadMyPermissions().catch(() => null)]);
      return true;
    } catch (err) {
      setRoleError(err?.response?.data?.message || 'Nie udało się zapisać roli.');
      return false;
    } finally {
      setSavingRole(false);
    }
  };

  const confirmDeleteRole = (role) => {
    openConfirm({
      title: 'Usuń rolę',
      message: `Czy na pewno chcesz usunąć rolę "${role.name}"? Przypisani użytkownicy zostaną przeniesieni do roli domyślnej.`,
      onConfirm: async () => {
        setRoleError('');
        try {
          await deleteAdminRole(role.id);
          await Promise.all([refreshAll(), loadMyPermissions().catch(() => null)]);
        } catch (err) {
          setRoleError(err?.response?.data?.message || 'Nie udało się usunąć roli.');
        }
      },
    });
  };

  const parseOptionalNonNegativeInt = (raw) => {
    if (raw === '' || raw === null || raw === undefined) return null;
    const n = Number(raw);
    return Number.isNaN(n) || n < 0 ? null : Math.floor(n);
  };

  const handleCreateUser = async (e) => {
    e.preventDefault();
    setUserError('');
    try {
      const selectedRoleId = newUser.appRoleId
        ? Number(newUser.appRoleId)
        : Number(resolveDefaultUserRoleId(roles)) || null;
      await createUser({
        username: newUser.username.trim(),
        email: newUser.email.trim(),
        password: newUser.password,
        appRoleId: selectedRoleId,
        aiDailyAnalysisLimit: parseOptionalNonNegativeInt(newUser.aiDailyAnalysisLimit),
        aiMonthlyTokenLimit: parseOptionalNonNegativeInt(newUser.aiMonthlyTokenLimit),
      });
      setNewUser({
        username: '',
        email: '',
        password: '',
        appRoleId: resolveDefaultUserRoleId(roles),
        aiDailyAnalysisLimit: '',
        aiMonthlyTokenLimit: '',
      });
      await refreshAll();
    } catch (err) {
      setUserError(err?.response?.data?.message || 'Nie udało się utworzyć użytkownika.');
    }
  };

  const handleToggleUserActive = async (user) => {
    if (isProtectedAdminUser(user)) return;
    setUserError('');
    try {
      await updateUser(user.id, { isActive: !user.isActive });
      await refreshAll();
    } catch (err) {
      setUserError(err?.response?.data?.message || 'Nie udało się zmienić statusu konta.');
    }
  };

  const startEditUser = (u) => {
    setUserError('');
    setEditingUserId(u.id);
    setEditUserForm({
      username: u.username,
      email: u.email,
      appRoleId: u.appRoleId != null ? String(u.appRoleId) : resolveDefaultUserRoleId(roles),
      aiDailyAnalysisLimit: u.aiDailyAnalysisLimit ?? '',
      aiMonthlyTokenLimit: u.aiMonthlyTokenLimit ?? '',
    });
  };

  const saveEditUser = async (id, user) => {
    setUserError('');
    try {
      const protectedUser = isProtectedAdminUser(user);
      await updateUser(id, {
        email: editUserForm.email.trim(),
        appRoleId: protectedUser
          ? user.appRoleId
          : editUserForm.appRoleId
          ? Number(editUserForm.appRoleId)
          : null,
        aiDailyAnalysisLimit: parseOptionalNonNegativeInt(editUserForm.aiDailyAnalysisLimit),
        aiMonthlyTokenLimit: parseOptionalNonNegativeInt(editUserForm.aiMonthlyTokenLimit),
        updateAiLimits: true,
      });
      setEditingUserId(null);
      await refreshAll();
    } catch (err) {
      setUserError(err?.response?.data?.message || 'Nie udało się zapisać zmian użytkownika.');
    }
  };

  const confirmDeleteUser = (u) => {
    if (isProtectedAdminUser(u)) return;
    openConfirm({
      title: 'Usuń użytkownika',
      message: `Czy na pewno chcesz usunąć konto użytkownika "${u.username}"?`,
      onConfirm: async () => {
        await deleteUser(u.id);
        await refreshAll();
      },
    });
  };

  return (
    <div className="space-y-10 text-black">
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

      <div className="space-y-4">
        <h2 className="text-2xl font-bold text-black">Zarządzanie Użytkownikami</h2>

        {userError && (
          <div className="p-3 bg-red-50 border-2 border-red-600 rounded-xl text-xs font-extrabold text-black flex items-center justify-between gap-2">
            <span>{userError}</span>
            <button
              type="button"
              onClick={() => setUserError('')}
              className="px-2 py-0.5 rounded hover:bg-red-100 cursor-pointer"
            >
              ✕
            </button>
          </div>
        )}

        <UserCreateForm
          newUser={newUser}
          onChange={setNewUser}
          roles={roles}
          onSubmit={handleCreateUser}
        />

        <UsersTable
          users={sortedUsers}
          roles={roles}
          editingUserId={editingUserId}
          editUserForm={editUserForm}
          setEditUserForm={setEditUserForm}
          isProtectedAdminUser={isProtectedAdminUser}
          onToggleSort={toggleUserSort}
          onToggleActive={handleToggleUserActive}
          onStartEdit={startEditUser}
          onSaveEdit={saveEditUser}
          onCancelEdit={() => setEditingUserId(null)}
          onConfirmDelete={confirmDeleteUser}
        />
      </div>

      <RolesSection
        roles={sortedRoles}
        resourcesCatalog={resourcesCatalog}
        savingRole={savingRole}
        roleError={roleError}
        onClearRoleError={() => setRoleError('')}
        onSaveRole={handleSaveRole}
        onToggleRoleSort={toggleRoleSort}
        onConfirmDeleteRole={confirmDeleteRole}
      />
    </div>
  );
}
