export function shortId(id) {
  return id ? id.slice(0, 8) : "—";
}

export function relativeTime(ms) {
  if (!ms) return "—";
  const diff = Date.now() - ms;
  if (diff < 1000) return "just now";
  if (diff < 60_000) return `${Math.floor(diff / 1000)}s ago`;
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)}m ago`;
  if (diff < 86_400_000) return `${Math.floor(diff / 3_600_000)}h ago`;
  return `${Math.floor(diff / 86_400_000)}d ago`;
}

export function msUntil(ms) {
  const diff = ms - Date.now();
  if (diff <= 0) return "now";
  if (diff < 60_000) return `${Math.ceil(diff / 1000)}s`;
  return `${Math.ceil(diff / 60_000)}m`;
}

export const EVENT_COLORS = {
  enqueued: "var(--text-faint)",
  enqueue_deduped: "var(--cyan)",
  claimed: "var(--blue)",
  completed: "var(--green)",
  retry_scheduled: "var(--amber)",
  dead_lettered: "var(--red)",
  requeued_after_crash: "var(--red)",
  duplicate_effect_prevented: "var(--cyan)",
  manual_retry: "var(--amber)",
  worker_spawned: "var(--green)",
  worker_crashed: "var(--red)",
  worker_stopped: "var(--text-faint)",
  worker_auto_replaced: "var(--blue)",
};

export function eventColor(type) {
  return EVENT_COLORS[type] || "var(--text-dim)";
}
