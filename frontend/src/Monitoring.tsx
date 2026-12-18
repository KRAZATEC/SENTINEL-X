import { useEffect, useState } from "react";
import { api } from "./api";

type Model = { id: string; name: string };
type Reading = {
  id: string;
  version: string;
  revision: number;
  created_at: string;
  incident_id?: string;
  state: string;
  report?: {
    metrics?: {
      count: number;
      label_count: number;
      error_rate: number;
      latency_ms: { p95: number };
      quality?: { accuracy?: number; mae?: number };
    };
    drift: {
      feature: string;
      ks?: number;
      js_divergence?: number;
      missing_delta: number;
      reasons: string[];
      warning?: string;
    }[];
    anomalies: {
      count: number;
      examples: {
        event_id: string;
        score: number;
        largest_median_deviation: string;
      }[];
    };
  };
};
type Incident = {
  title: string;
  status: string;
  severity: string;
  evidence_ids: string[];
};

function Report({ reading, org }: { reading: Reading; org: string }) {
  const [incident, setIncident] = useState<Incident>();
  const [error, setError] = useState(false);
  useEffect(() => {
    if (reading.incident_id)
      api<Incident>("incidents/" + reading.incident_id, org)
        .then(setIncident)
        .catch(() => setError(true));
  }, [reading.incident_id, org]);
  const m = reading.report?.metrics;
  if (!m)
    return (
      <p>
        {reading.state === "PENDING"
          ? "Waiting for evaluation…"
          : "The worker rejected this input."}
      </p>
    );
  const quality =
    m.quality?.accuracy != null
      ? (100 * m.quality.accuracy).toFixed(1) + "%"
      : (m.quality?.mae?.toFixed(3) ?? "No labels");
  return (
    <>
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 py-5">
        {Object.entries({
          Predictions: m.count,
          "p95 latency": m.latency_ms.p95.toFixed(1) + " ms",
          "Error rate": (100 * m.error_rate).toFixed(1) + "%",
          [m.quality?.mae != null ? "MAE" : "Accuracy"]: quality,
        }).map(([name, value]) => (
          <div className="rounded-xl border p-3" key={name}>
            <p>{name}</p>
            <strong className="block mt-1 text-xl">{value}</strong>
          </div>
        ))}
      </div>
      <p>
        {m.label_count} labelled successes · {reading.report?.anomalies.count}{" "}
        anomaly flags · Revision {reading.revision}
      </p>
      {incident && (
        <div className="rounded-xl p-4 my-4 border border-amber-500">
          <small>
            {incident.severity} / {incident.status}
          </small>
          <h3>{incident.title}</h3>
          <p className="break-all">
            Evidence {incident.evidence_ids.join(", ")}
          </p>
        </div>
      )}
      {error && <p role="alert">Could not load the associated incident.</p>}
      <h3 className="mt-5 font-semibold">Feature changes</h3>
      <div className="overflow-auto">
        <table className="w-full text-left text-sm">
          <thead>
            <tr>
              {["Feature", "KS", "JS bits", "Missing Δ", "Explanation"].map(
                (s) => (
                  <th key={s} className="py-3 pr-4">
                    {s}
                  </th>
                ),
              )}
            </tr>
          </thead>
          <tbody>
            {reading.report?.drift.map((d) => (
              <tr key={d.feature} className="border-t">
                <td className="py-3 pr-4">{d.feature}</td>
                <td>{d.ks?.toFixed(3) ?? "—"}</td>
                <td>{d.js_divergence?.toFixed(3) ?? "—"}</td>
                <td>{(100 * d.missing_delta).toFixed(1)} pp</td>
                <td>
                  {d.reasons.join(", ") || d.warning || "Within thresholds"}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {!!reading.report?.anomalies.examples.length && (
        <details>
          <summary>Top anomaly scores</summary>
          {reading.report.anomalies.examples.map((a) => (
            <p className="break-all" key={a.event_id}>
              {a.score.toFixed(3)} · Largest median deviation in{" "}
              {a.largest_median_deviation} · {a.event_id}
            </p>
          ))}
        </details>
      )}
    </>
  );
}

function History({ org, model }: { org: string; model: string }) {
  const [rows, setRows] = useState<Reading[]>();
  const [chosen, setChosen] = useState("");
  const [error, setError] = useState(false);
  useEffect(() => {
    let active = true;
    let timer: number;
    async function load() {
      try {
        const results = await api<Reading[]>(
          "models/" + model + "/health",
          org,
        );
        if (active) {
          setRows(results);
          setError(false);
        }
      } catch {
        if (active) {
          setError(true);
          setRows(undefined);
        }
      } finally {
        if (active) timer = window.setTimeout(load, 10000);
      }
    }
    void load();
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [model, org]);
  if (error) return <p role="alert">Monitoring data unavailable. Retrying…</p>;
  if (!rows) return <p>Loading windows…</p>;
  if (rows.length === 0)
    return (
      <p>
        No windows yet. Configure a baseline and submit a batch through the SDK.
      </p>
    );
  const current = rows.find((r) => r.id === chosen) ?? rows[0];
  const max = Math.max(
    1,
    ...rows.map((r) => r.report?.metrics?.latency_ms.p95 ?? 0),
  );
  return (
    <>
      <p className="mt-6">
        p95 latency by batch · oldest to newest · refreshes every 10 seconds
      </p>
      <div className="flex gap-1 items-end h-24 my-3">
        {[...rows].reverse().map((r) => {
          const latency = r.report?.metrics?.latency_ms.p95;
          const text =
            new Date(r.created_at).toLocaleString() +
            " · " +
            r.state +
            " · " +
            (latency == null ? "—" : latency.toFixed(2) + " ms");
          return (
            <button
              key={r.id}
              title={text}
              aria-label={text}
              aria-pressed={r.id === current.id}
              onClick={() => setChosen(r.id)}
              style={{
                height: Math.max(7, ((latency ?? 0) * 100) / max) + "%",
                background:
                  r.state === "DRIFT"
                    ? "#eb993b"
                    : latency == null
                      ? "#7d8799"
                      : "#397aec",
              }}
              className={
                "flex-1 max-w-14 rounded-t-md p-0 " +
                (r.id === current.id
                  ? "ring-2 ring-offset-2 ring-blue-400"
                  : "")
              }
            />
          );
        })}
      </div>
      <div className="row">
        <small>
          {current.version} · {current.state}
        </small>
        <p>{new Date(current.created_at).toLocaleString()}</p>
        {chosen && <button onClick={() => setChosen("")}>Follow latest</button>}
      </div>
      <Report
        key={current.id + current.revision + current.state}
        reading={current}
        org={org}
      />
    </>
  );
}

export function Monitoring({ org, project }: { org: string; project: string }) {
  const [models, setModels] = useState<Model[]>();
  const [selected, setSelected] = useState("");
  const [error, setError] = useState(false);
  useEffect(() => {
    async function load() {
      const all: Model[] = [];
      for (let i = 0; ; i++) {
        const batch = await api<Model[]>(
          "models?projectId=" + project + "&size=100&page=" + i,
          org,
        );
        all.push(...batch);
        if (batch.length < 100) break;
      }
      setModels(all);
      setSelected(all[0]?.id ?? "");
    }
    void load().catch(() => setError(true));
  }, [org, project]);
  return (
    <section className="my-5 p-5 rounded-xl bg-[var(--bg)]">
      <h2 className="mb-4">Model monitoring</h2>
      {error ? (
        <p role="alert">Unable to load models.</p>
      ) : !models ? (
        <p>Loading models…</p>
      ) : models.length === 0 ? (
        <p>No registered models in this project.</p>
      ) : (
        <>
          <label>
            Model
            <select
              value={selected}
              onChange={(e) => setSelected(e.target.value)}
            >
              {models.map((m) => (
                <option key={m.id} value={m.id}>
                  {m.name}
                </option>
              ))}
            </select>
          </label>
          <History key={selected} org={org} model={selected} />
        </>
      )}
    </section>
  );
}
