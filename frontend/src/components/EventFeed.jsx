import { relativeTime, eventColor } from "../lib/format";

export default function EventFeed({ events }) {
  return (
    <div className="panel grow accent-cyan">
      <div className="panel-header">
        <span>Live Feed</span>
        <span className="dim">last {events.length}</span>
      </div>
      <div className="panel-body">
        <ul className="event-feed">
          {events.length === 0 && (
            <li className="event-row"><span className="dim">Nothing yet.</span></li>
          )}
          {events.map((e) => (
            <li className="event-row" key={e.id}>
              <span className="event-time">{relativeTime(e.at)}</span>
              <span className="event-dot" style={{ background: eventColor(e.type) }} />
              <span className="event-msg">{e.message}</span>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}
