import StatTile from "./StatTile";

function series(history, pick) {
  return history.map(pick);
}

export default function StatsGrid({ stats, history }) {
  if (!stats) return <div className="stats-wrap" />;

  const { counts, workers, counters, throughputPerMinute } = stats;

  return (
    <div className="stats-wrap">
      <div className="stats-card">
        <div className="stats-card-label queue">
          <span className="label-dot" />
          Queue
        </div>
        <div className="stats-row">
          <StatTile
            label="Pending"
            value={counts.pending}
            colorClass="amber"
            sparkData={series(history, (h) => h.counts.pending)}
            sparkColor="var(--amber)"
          />
          <StatTile
            label="Processing"
            value={counts.processing}
            colorClass="blue"
            sparkData={series(history, (h) => h.counts.processing)}
            sparkColor="var(--blue)"
          />
          <StatTile
            label="Completed"
            value={counts.completed}
            colorClass="green"
            sparkData={series(history, (h) => h.counts.completed)}
            sparkColor="var(--green)"
            sub={`${throughputPerMinute}/min throughput`}
          />
          <StatTile
            label="Dead Letter"
            value={counts.dead_letter}
            colorClass="red"
            sparkData={series(history, (h) => h.counts.dead_letter)}
            sparkColor="var(--red)"
          />
        </div>
      </div>

      <div className="stats-card">
        <div className="stats-card-label ops">
          <span className="label-dot" />
          Workers &amp; Reliability
        </div>
        <div className="stats-row">
          <StatTile
            label="Workers Alive"
            value={workers.idle + workers.busy}
            colorClass="green"
            sub={`${workers.idle} idle / ${workers.busy} busy`}
          />
          <StatTile
            label="Workers Crashed"
            value={workers.crashed}
            colorClass="red"
            sparkData={series(history, (h) => h.workers.crashed)}
            sparkColor="var(--red)"
            sub={`${counters.workerCrashesTotal} all-time`}
          />
          <StatTile
            label="Transient Retries"
            value={counters.failedTransient}
            colorClass="amber"
            sparkData={series(history, (h) => h.counters.failedTransient)}
            sparkColor="var(--amber)"
            sub={`${counters.crashRequeues} from crashed workers`}
          />
          <StatTile
            label="Dup Effects Blocked"
            value={counters.duplicateEffectsPrevented}
            colorClass="cyan"
            sub="idempotency ledger saves"
          />
        </div>
      </div>
    </div>
  );
}
