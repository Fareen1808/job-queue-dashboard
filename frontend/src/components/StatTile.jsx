import Sparkline from "./Sparkline";

export default function StatTile({ label, value, colorClass, sparkData, sparkColor, sub }) {
  return (
    <div className="stat-tile">
      <div className="stat-label">{label}</div>
      <div className={`stat-value tabular ${colorClass || ""}`}>{value}</div>
      {sparkData ? <Sparkline data={sparkData} color={sparkColor} /> : null}
      {sub ? <div className="stat-sub">{sub}</div> : null}
    </div>
  );
}
