import { useMemo, useSyncExternalStore } from 'react';
import {
  canViewResourceTab,
  filterAccessibleResources,
  getMyPermissionsState,
  getRoleStoreSnapshot,
  hasResourceAction,
  subscribeRoleStore,
} from '../rolesStore';

export function useAccessibleResources(resourceType, items) {
  const snapshot = useSyncExternalStore(subscribeRoleStore, getRoleStoreSnapshot);
  return useMemo(() => {
    void snapshot;
    return filterAccessibleResources(resourceType, items);
  }, [resourceType, items, snapshot]);
}

export function useUserPermissions() {
  const snapshot = useSyncExternalStore(subscribeRoleStore, getRoleStoreSnapshot);
  return useMemo(() => {
    void snapshot;
    const state = getMyPermissionsState();
    const isAdmin = Boolean(state?.isAdmin);
    return {
      state,
      loaded: state !== null,
      isAdmin,
      appRoleName: state?.appRoleName || (isAdmin ? 'Administrator' : 'Użytkownik'),
      hasAction: (resourceType, action) => hasResourceAction(resourceType, action),
      canViewTab: (resourceType) => canViewResourceTab(resourceType),
    };
  }, [snapshot]);
}
