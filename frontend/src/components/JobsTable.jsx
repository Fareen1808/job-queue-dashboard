import { relativeTime, shortId, msUntil } from "../lib/format";

const TABS = [
  { key: "", label: "All" },
  { key: "pending", label: "Pending" },
  { key: "processing", label: "Processing" },
  { key: "completed", label: "Completed" },
  { key: "dead_letter", label: "DLQ" },
];

function StatusBadge({ status }) {
  const key = status.toLowerCase();
  const label = key === "dead_letter" ? "DLQ" : key;
  return (
    <span className={`badge ${key}`}>
      <span className="badge-dot" />
      {label}
    </span>
  );
}

export default function JobsTable({ jobs, filter, onFilterChange, onRetry, count }) {
  return (
    <div className="panel grow accent-blue">
      <div className="panel-header">
        <div className="tabs">
          {TABS.map((t) => (
            <button
              key={t.key}
              className={`tab ${filter === t.key ? "active" : ""}`}
              onClick={() => onFilterChange(t.key)}
            >
              {t.label}
            </button>
          ))}
        </div>
        <span className="dim">{count} shown</span>
      </div>
      <div className="panel-body">
        <table>
          <thead>
            <tr>
              <th>ID</th>
              <th>Type</th>
              <th>Status</th>
              <th>Attempts</th>
              <th>Idempotency</th>
              <th>Updated</th>
              <th>Detail</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {jobs.length === 0 && (
              <tr className="empty-row">
                <td colSpan={8}>No jobs in this view yet — enqueue one from the panel on the right.</td>
              </tr>
            )}
            {jobs.map((job) => (
              <tr key={job.id}>
                <td className="mono-id">{shortId(job.id)}</td>
                <td>{job.type}</td>
                <td><StatusBadge status={job.status} /></td>
                <td className="tabular">
                  {job.attempts}/{job.maxAttempts}
                </td>
                <td className="mono-id">{job.idempotencyKey ? shortId(job.idempotencyKey) : "—"}</td>
                <td className="dim">{relativeTime(job.updatedAt)}</td>
                <td>
                  {job.status === "DEAD_LETTER" && job.lastError ? (
                    <span className="cell-error" title={job.lastError}>{job.lastError}</span>
                  ) : job.status === "PENDING" && job.nextRunAt > Date.now() ? (
                    <span className="dim">retry in {msUntil(job.nextRunAt)}</span>
                  ) : job.status === "COMPLETED" ? (
                    <span className="dim">ok</span>
                  ) : (
                    <span className="faint">—</span>
                  )}
                </td>
                <td>
                  {job.status === "DEAD_LETTER" && (
                    <button className="btn btn-xs btn-amber" onClick={() => onRetry(job.id)}>
                      Retry
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
