const BASE = `${import.meta.env.VITE_API_URL}/api`;

async function request(path, options) {
  const res = await fetch(`${BASE}${path}`, {
    headers: { "Content-Type": "application/json" },
    ...options,
  });
  if (!res.ok) {
    const body = await res.json().catch(() => ({}));
    throw new Error(body.error || `${res.status} ${res.statusText}`);
  }
  return res.status === 204 ? null : res.json();
}

export const api = {
  getStats: () => request("/stats"),
  getJobs: (status, limit = 100) =>
    request(`/jobs?limit=${limit}${status ? `&status=${status}` : ""}`),
  getJobTypes: () => request("/job-types"),
  getWorkers: () => request("/workers"),
  getEvents: (limit = 40) => request(`/events?limit=${limit}`),
  enqueueJob: (payload) =>
    request("/jobs", { method: "POST", body: JSON.stringify(payload) }),
  burstJobs: (count) =>
    request("/jobs/burst", { method: "POST", body: JSON.stringify({ count }) }),
  retryJob: (id) => request(`/jobs/${id}/retry`, { method: "POST" }),
  spawnWorkers: (count) =>
    request("/workers", { method: "POST", body: JSON.stringify({ count }) }),
  crashWorker: (id) => request(`/workers/${id}/crash`, { method: "POST" }),
  stopWorker: (id) => request(`/workers/${id}`, { method: "DELETE" }),
};
