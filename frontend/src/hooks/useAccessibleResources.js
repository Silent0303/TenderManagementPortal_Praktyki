import { useMemo, useSyncExternalStore } from 'react';
import {
  canViewResourceTab,
  getMyPermissionsState,
  getRoleStoreSnapshot,
  hasResourceAction,
  subscribeRoleStore,
} from '../rolesStore';

export function useUserPermissions() {
  const snapshot = useSyncExternalStore(subscribeRoleStore, getRoleStoreSnapshot);
  return useMemo(() => {
    void snapshot;
    const state = getMyPermissionsState();
    const isAdmin = Boolean(state?.isAdmin);
    return {
      isAdmin,
      appRoleName: state?.appRoleName || (isAdmin ? 'Administrator' : 'Użytkownik'),
      hasAction: (resourceType, action) => hasResourceAction(resourceType, action),
      canViewTab: (resourceType) => canViewResourceTab(resourceType),
    };
  }, [snapshot]);
}
