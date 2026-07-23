import { useCallback, useEffect, useRef, useState } from "react";
import { api } from "./lib/api";
import StatsGrid from "./components/StatsGrid";
import JobsTable from "./components/JobsTable";
import WorkersPanel from "./components/WorkersPanel";
import EventFeed from "./components/EventFeed";
import EnqueueForm from "./components/EnqueueForm";
import "./app.css";

const POLL_MS = 1500;
const MAX_HISTORY = 40;

export default function App() {
  const [stats, setStats] = useState(null);
  const [history, setHistory] = useState([]);
  const [jobs, setJobs] = useState([]);
  const [workers, setWorkers] = useState([]);
  const [events, setEvents] = useState([]);
  const [jobTypes, setJobTypes] = useState([]);
  const [filter, setFilter] = useState("");
  const [error, setError] = useState(null);
  const [connected, setConnected] = useState(true);
  const filterRef = useRef(filter);
  filterRef.current = filter;

  useEffect(() => {
    api.getJobTypes().then(setJobTypes).catch(() => {});
  }, []);

  const refresh = useCallback(async () => {
    try {
      const [statsRes, jobsRes, workersRes, eventsRes] = await Promise.all([
        api.getStats(),
        api.getJobs(filterRef.current || undefined, 150),
        api.getWorkers(),
        api.getEvents(60),
      ]);
      setStats(statsRes);
      setHistory((prev) => [...prev.slice(-(MAX_HISTORY - 1)), statsRes]);
      setJobs(jobsRes);
      setWorkers(workersRes);
      setEvents(eventsRes);
      setConnected(true);
    } catch (err) {
      setConnected(false);
      setError(err.message);
    }
  }, []);

  useEffect(() => {
    refresh();
    const id = setInterval(refresh, POLL_MS);
    return () => clearInterval(id);
  }, [refresh, filter]);

  function flashError(err) {
    setError(err.message || String(err));
    setTimeout(() => setError(null), 4000);
  }

  async function handleEnqueue(payload) {
    try {
      await api.enqueueJob(payload);
      refresh();
    } catch (err) {
      flashError(err);
    }
  }

  async function handleBurst(count) {
    try {
      await api.burstJobs(count);
      refresh();
    } catch (err) {
      flashError(err);
    }
  }

  async function handleRetry(id) {
    try {
      await api.retryJob(id);
      refresh();
    } catch (err) {
      flashError(err);
    }
  }

  async function handleSpawnWorkers(count) {
    try {
      await api.spawnWorkers(count);
      refresh();
    } catch (err) {
      flashError(err);
    }
  }

  async function handleCrashWorker(id) {
    try {
      await api.crashWorker(id);
      refresh();
    } catch (err) {
      flashError(err);
    }
  }

  async function handleStopWorker(id) {
    try {
      await api.stopWorker(id);
      refresh();
    } catch (err) {
      flashError(err);
    }
  }

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <span className="brand-mark">JOB<span>Q</span></span>
          <span className="brand-sub">retry · backoff · dlq · idempotent workers</span>
        </div>
        <div className="topbar-actions">
          <span className="live-indicator">
            <span className={`live-dot ${connected ? "" : "error"}`} />
            {connected ? "live" : "disconnected"}
          </span>
          <button className="btn" onClick={() => handleSpawnWorkers(4)}>+4 Workers</button>
          <button className="btn btn-primary" onClick={() => handleBurst(20)}>Burst x20</button>
        </div>
      </header>

      <StatsGrid stats={stats} history={history} />

      <div className="layout">
        <div className="col">
          <JobsTable
            jobs={jobs}
            filter={filter}
            onFilterChange={setFilter}
            onRetry={handleRetry}
            count={jobs.length}
          />
        </div>
        <div className="col">
          <EnqueueForm
            jobTypes={jobTypes}
            onEnqueue={handleEnqueue}
            onBurst={handleBurst}
            onSpawnWorkers={handleSpawnWorkers}
          />
          <WorkersPanel workers={workers} onCrash={handleCrashWorker} onStop={handleStopWorker} />
          <EventFeed events={events} />
        </div>
      </div>

      <footer className="footer">
        <span>backend: spring boot · in-memory queue · visibility-timeout reaper · idempotency ledger</span>
        <span>polling every {POLL_MS}ms</span>
      </footer>

      {error && <div className="toast">{error}</div>}
    </div>
  );
}
