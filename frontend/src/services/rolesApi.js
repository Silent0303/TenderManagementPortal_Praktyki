import api from '../api';

export const getMyPermissions = async () => {
  const res = await api.get('/permissions/me');
  return res.data;
};

export const getAdminRoles = async () => {
  const res = await api.get('/admin/roles');
  return res.data || [];
};

export const createAdminRole = async (payload) => {
  const res = await api.post('/admin/roles', payload);
  return res.data;
};

export const updateAdminRole = async (id, payload) => {
  const res = await api.put(`/admin/roles/${id}`, payload);
  return res.data;
};

export const deleteAdminRole = async (id) => {
  await api.delete(`/admin/roles/${id}`);
};

export const getResourcesCatalog = async () => {
  const res = await api.get('/admin/roles/resources-catalog');
  return res.data || { endpoints: [], keywords: [], smtp: [], aiConfigs: [] };
};

export const getResourceGrantSummaries = async (resourceType) => {
  const res = await api.get(`/admin/roles/grants/${resourceType}`);
  return res.data || {};
};

export const getResourceGrants = async (resourceType, resourceId) => {
  const res = await api.get(`/admin/roles/grants/${resourceType}/${resourceId}`);
  return res.data;
};

export const updateResourceGrants = async (resourceType, resourceId, payload) => {
  const res = await api.put(`/admin/roles/grants/${resourceType}/${resourceId}`, payload);
  return res.data;
};
