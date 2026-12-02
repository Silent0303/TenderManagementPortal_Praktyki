import api from '../api';

export const listAiAnalyses = () =>
  api.get('/ai-analysis').then((r) => r.data || []);

export const getAiUsageStatus = () =>
  api.get('/ai-analysis/usage').then((r) => r.data);

export const getAiAnalysis = (id) =>
  api.get(`/ai-analysis/${id}`).then((r) => r.data);

export const previewRunForAi = (runId) =>
  api.get(`/ai-analysis/runs/${runId}/preview`).then((r) => r.data);

export const getTenderForAnalysis = (analysisId, tenderId) =>
  api.get(`/ai-analysis/${analysisId}/tenders/${tenderId}`).then((r) => r.data);

export const runAiAnalysis = (payload) =>
  api.post('/ai-analysis/run', payload, { timeout: 185000 }).then((r) => r.data);

export const observeFromAiAnalysis = (analysisId, tenderIds) =>
  api.post(`/ai-analysis/${analysisId}/observe`, { tenderIds }).then((r) => r.data);

export const deleteAiAnalysis = (id) =>
  api.delete(`/ai-analysis/${id}`);
