import { useState } from "react";

export default function EnqueueForm({ jobTypes, onEnqueue, onBurst, onSpawnWorkers }) {
  const [type, setType] = useState("send_email");
  const [idempotencyKey, setIdempotencyKey] = useState("");
  const [maxAttempts, setMaxAttempts] = useState("");
  const [burstCount, setBurstCount] = useState(10);

  const selected = jobTypes.find((t) => t.key === type);

  function submit(e) {
    e.preventDefault();
    onEnqueue({
      type,
      idempotencyKey: idempotencyKey.trim() || undefined,
      maxAttempts: maxAttempts ? Number(maxAttempts) : undefined,
    });
    setIdempotencyKey("");
  }

  return (
    <div className="panel accent-green">
      <div className="panel-header">
        <span>Enqueue</span>
      </div>
      <form className="enqueue-form" onSubmit={submit}>
        <div className="field">
          <label>Job type</label>
          <select className="select" value={type} onChange={(e) => setType(e.target.value)}>
            {jobTypes.map((t) => (
              <option key={t.key} value={t.key}>{t.label}</option>
            ))}
          </select>
        </div>

        <div className="enqueue-row">
          <div className="field">
            <label>Idempotency key</label>
            <input
              className="input"
              placeholder="optional"
              value={idempotencyKey}
              onChange={(e) => setIdempotencyKey(e.target.value)}
            />
          </div>
          <div className="field">
            <label>Max attempts</label>
            <input
              className="input"
              type="number"
              min="1"
              placeholder="5"
              value={maxAttempts}
              onChange={(e) => setMaxAttempts(e.target.value)}
            />
          </div>
        </div>

        {selected?.hasExternalEffect && (
          <div className="hint">
            This type simulates an external side effect (e.g. a charge). Reuse the same
            idempotency key on two submissions to see the dedupe kick in.
          </div>
        )}

        <div className="enqueue-actions">
          <button className="btn btn-primary" type="submit">Enqueue</button>
        </div>
      </form>

      <div className="enqueue-form">
        <div className="field">
          <label>Burst count</label>
          <input
            className="input"
            type="number"
            min="1"
            max="200"
            value={burstCount}
            onChange={(e) => setBurstCount(e.target.value)}
          />
        </div>
        <div className="enqueue-actions">
          <button className="btn" onClick={() => onBurst(Number(burstCount) || 10)}>
            Fire burst
          </button>
          <button className="btn" onClick={() => onSpawnWorkers(1)}>
            + Worker
          </button>
        </div>
      </div>
    </div>
  );
}
