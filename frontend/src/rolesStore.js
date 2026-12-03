import { getMyPermissions } from './services/rolesApi';

export const RESOURCE_TYPES = {
  ENDPOINT: 'ENDPOINT',
  KEYWORD: 'KEYWORD_CATEGORY',
  SMTP: 'SMTP_ACCOUNT',
  AI: 'AI_CONFIG',
};

export const RESOURCE_META = [
  {
    type: RESOURCE_TYPES.ENDPOINT,
    permKey: 'ENDPOINTS',
    catalogKey: 'endpoints',
    label: 'Endpointy',
    actions: [
      { key: 'use', label: 'Używanie', hint: 'Korzystanie z endpointów w Wyszukiwarce i Automatyzacji' },
      { key: 'view', label: 'Podgląd zakładki', hint: 'Widoczność zakładki Endpointy oraz testowanie połączeń' },
      { key: 'manage', label: 'Zarządzanie', hint: 'Dodawanie, edycja, usuwanie i testowanie endpointów (wymaga podglądu)' },
    ],
  },
  {
    type: RESOURCE_TYPES.KEYWORD,
    permKey: 'KEYWORDS',
    catalogKey: 'keywords',
    label: 'Słowa kluczowe',
    actions: [
      { key: 'use', label: 'Używanie', hint: 'Korzystanie z kategorii słów kluczowych w Wyszukiwarce i Automatyzacji' },
      { key: 'view', label: 'Podgląd zakładki', hint: 'Widoczność zakładki Słowa kluczowe i przypisanych kategorii' },
      { key: 'manage', label: 'Zarządzanie', hint: 'Dodawanie, edycja i usuwanie kategorii słów kluczowych' },
    ],
  },
  {
    type: RESOURCE_TYPES.SMTP,
    permKey: 'SMTP',
    catalogKey: 'smtp',
    label: 'Konta SMTP',
    actions: [
      { key: 'use', label: 'Używanie', hint: 'Wysyłka raportów z użyciem przypisanych kont SMTP' },
      { key: 'view', label: 'Podgląd zakładki', hint: 'Widoczność zakładki SMTP i przypisanych kont' },
      { key: 'manage', label: 'Zarządzanie', hint: 'Dodawanie, edycja i usuwanie kont SMTP' },
    ],
  },
  {
    type: RESOURCE_TYPES.AI,
    permKey: 'AI_CONFIGS',
    catalogKey: 'aiConfigs',
    label: 'Integracje AI',
    actions: [
      { key: 'use', label: 'Używanie', hint: 'Korzystanie z przypisanych kluczy AI w Analizie AI' },
      { key: 'view', label: 'Podgląd zakładki', hint: 'Widoczność zakładki Integracje AI i przypisanych konfiguracji' },
      { key: 'manage', label: 'Zarządzanie', hint: 'Dodawanie, edycja i usuwanie konfiguracji AI' },
    ],
  },
];

export function createEmptyRolePermissions() {
  return {
    ENDPOINTS: { use: true, view: false, manage: false, allVisible: false },
    KEYWORDS: { use: true, view: false, manage: false, allVisible: false },
    SMTP: { use: true, view: false, manage: false, allVisible: false },
    AI_CONFIGS: { use: true, view: false, manage: false, allVisible: false },
  };
}

export function normalizeResourceType(raw) {
  const upper = String(raw || '').trim().toUpperCase();
  switch (upper) {
    case 'ENDPOINT':
    case 'ENDPOINTS':
      return RESOURCE_TYPES.ENDPOINT;
    case 'KEYWORD':
    case 'KEYWORDS':
    case 'KEYWORD_CATEGORY':
    case 'KEYWORD_CATEGORIES':
      return RESOURCE_TYPES.KEYWORD;
    case 'SMTP':
    case 'SMTP_ACCOUNT':
    case 'SMTP_ACCOUNTS':
      return RESOURCE_TYPES.SMTP;
    case 'AI':
    case 'AI_CONFIG':
    case 'AI_CONFIGS':
      return RESOURCE_TYPES.AI;
    default:
      return upper;
  }
}

function toPermissionKey(resourceType) {
  const norm = normalizeResourceType(resourceType);
  switch (norm) {
    case RESOURCE_TYPES.ENDPOINT:
      return 'ENDPOINTS';
    case RESOURCE_TYPES.KEYWORD:
      return 'KEYWORDS';
    case RESOURCE_TYPES.SMTP:
      return 'SMTP';
    case RESOURCE_TYPES.AI:
      return 'AI_CONFIGS';
    default:
      return null;
  }
}

let permissionsState = null;
let roleStoreVersion = 0;

function notifyRolesUpdated() {
  roleStoreVersion += 1;
  window.dispatchEvent(new Event('rolesUpdated'));
}

export function subscribeRoleStore(listener) {
  window.addEventListener('rolesUpdated', listener);
  return () => {
    window.removeEventListener('rolesUpdated', listener);
  };
}

export function getRoleStoreSnapshot() {
  return roleStoreVersion;
}

export function getMyPermissionsState() {
  return permissionsState;
}

export async function loadMyPermissions() {
  const data = await getMyPermissions();
  permissionsState = data || null;
  notifyRolesUpdated();
  return permissionsState;
}

export function clearPermissionsStore() {
  permissionsState = null;
  notifyRolesUpdated();
}

export function isCurrentUserAdmin() {
  return Boolean(permissionsState?.isAdmin);
}

export function getResourcePermissions(resourceType) {
  const permKey = toPermissionKey(resourceType);
  if (!permKey) {
    return { use: false, view: false, manage: false, allVisible: false };
  }
  if (permissionsState?.isAdmin) {
    return { use: true, view: true, manage: true, allVisible: true };
  }
  const section = permissionsState?.permissions?.[permKey];
  if (!section) {
    return { use: false, view: false, manage: false, allVisible: false };
  }
  const manage = Boolean(section.manage);
  const view = Boolean(section.view) || manage;
  return {
    use: Boolean(section.use),
    view,
    manage,
    allVisible: Boolean(section.allVisible),
  };
}

export function hasResourceAction(resourceType, action) {
  if (permissionsState?.isAdmin) return true;
  const perms = getResourcePermissions(resourceType);
  const key = String(action || '').toLowerCase();
  if (key === 'view') return Boolean(perms.view || perms.manage);
  return Boolean(perms[key]);
}

export function canViewResourceTab(resourceType) {
  if (permissionsState?.isAdmin) return true;
  const perms = getResourcePermissions(resourceType);
  return Boolean(perms.view || perms.manage);
}

export function canAccessResource(resourceType, resourceId) {
  if (resourceId === null || resourceId === undefined) return false;
  if (!permissionsState) return true;
  if (permissionsState.isAdmin) return true;
  const norm = normalizeResourceType(resourceType);
  if (permissionsState.allVisibleByType?.[norm]) return true;
  const allowedIds = permissionsState.accessibleResourceIds?.[norm];
  if (!Array.isArray(allowedIds)) return false;
  return allowedIds.includes(Number(resourceId));
}

export function filterAccessibleResources(resourceType, items) {
  if (!Array.isArray(items)) return [];
  if (!permissionsState || permissionsState.isAdmin) return items;
  const norm = normalizeResourceType(resourceType);
  if (permissionsState.allVisibleByType?.[norm]) return items;
  const allowedSet = new Set((permissionsState.accessibleResourceIds?.[norm] || []).map(Number));
  return items.filter((item) => item?.id != null && allowedSet.has(Number(item.id)));
}
