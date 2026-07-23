import { shortId, relativeTime } from "../lib/format";

export default function WorkersPanel({ workers, onCrash, onStop }) {
  const alive = workers.filter((w) => w.status === "IDLE" || w.status === "BUSY").length;

  return (
    <div className="panel grow accent-amber">
      <div className="panel-header">
        <span>Workers</span>
        <span className="dim">{alive} alive / {workers.length} shown</span>
      </div>
      <div className="panel-body">
        {workers.length === 0 && (
          <div style={{ padding: 14 }} className="dim">No workers yet.</div>
        )}
        {workers.map((w) => {
          const status = w.status.toLowerCase();
          const canCrash = status === "idle" || status === "busy";
          const canStop = status === "idle";
          return (
            <div className="worker-row" key={w.id}>
              <span className={`badge ${status}`}>
                <span className="badge-dot" />
                {status}
              </span>
              <div>
                <div className="worker-id">{shortId(w.id)}</div>
                <div className="worker-meta">
                  {w.jobsProcessed} done · {w.crashes} crash{w.crashes === 1 ? "" : "es"}
                  {w.status === "BUSY" && w.currentJobId ? ` · running ${shortId(w.currentJobId)}` : ""}
                  {w.status === "CRASHED" && w.crashedAt ? ` · ${relativeTime(w.crashedAt)}` : ""}
                </div>
              </div>
              <div className="worker-actions">
                {canCrash && (
                  <button className="btn btn-xs btn-danger" onClick={() => onCrash(w.id)}>
                    Crash
                  </button>
                )}
                {canStop && (
                  <button className="btn btn-xs" onClick={() => onStop(w.id)}>
                    Stop
                  </button>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
