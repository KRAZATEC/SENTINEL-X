import { Workspace } from "./Workspace";
import { useState, useEffect } from "react";
import { createRoot } from "react-dom/client";
import { state, type Sample } from "./status";
import "./style.css";

const details: Record<string, string> = {
  PostgreSQL: "Vector query",
  Redis: "Cache ping",
  Kafka: "Broker discovery",
  MinIO: "Object storage readiness",
  "AI engine": "Authenticated service probe",
};
function App() {
  const [system, setSystem] = useState(location.hash === "#status");
  const [sample, setSample] = useState<Sample | null>(null);
  const [failed, setFailed] = useState(false);
  const [light, setLight] = useState(localStorage.theme === "light");
  useEffect(() => {
    async function update() {
      try {
        const res = await fetch("/api/v1/system/status", {
          cache: "no-store",
          signal: AbortSignal.timeout(4000),
        });
        if (!res.ok) throw Error();
        const body = await res.json();
        if (!body?.checks || typeof body.observedAt !== "string") throw Error();
        setSample(body);
        setFailed(false);
      } catch {
        setFailed(true);
      }
    }
    void update();
    const handle = setInterval(update, 5000);
    return () => clearInterval(handle);
  }, []);
  const status = state(sample, failed);
  const fresh = ["Operational", "Degraded"].includes(status);
  const entries = Object.entries(sample?.checks ?? {});
  return (
    <div className={light ? "light" : ""}>
      <div className="min-h-screen bg-[var(--bg)] px-5 py-8 sm:px-12">
        <main className="max-w-4xl mx-auto">
          <header className="flex justify-between items-center flex-wrap gap-4 border-b pb-6">
            <div className="tracking-[.21em] font-bold flex items-center gap-3">
              <svg
                width="30"
                height="32"
                viewBox="0 0 30 32"
                aria-hidden="true"
              >
                <path
                  fill="#478aff"
                  d="M15 0 29 5v10L15 32 1 15V5zm0 6-8 3v4l8 10 8-10V9z"
                />
              </svg>
              SENTINEL X
            </div>
            <button
              className="ml-auto text-sm"
              onClick={() => {
                location.hash = system ? "workspace" : "status";
                setSystem(!system);
              }}
            >
              {system ? "Workspace" : "System status"}
            </button>
            <button
              className="border rounded-lg px-3 py-2 text-sm cursor-pointer"
              onClick={() => {
                localStorage.theme = light ? "dark" : "light";
                setLight(!light);
              }}
            >
              {light ? "Dark" : "Light"} theme
            </button>
          </header>
          <div hidden={system}>
            <Workspace />
          </div>
          <div hidden={!system}>
            <p className="mt-14 font-mono text-xs tracking-widest text-[var(--accent)]">
              LOCAL / FOUNDATION
            </p>
            <h1 className="text-4xl font-semibold tracking-tight my-4">
              System status
            </h1>
            <section className="mt-8 border rounded-2xl overflow-hidden">
              <div className="p-6 flex flex-wrap gap-3 justify-between items-center bg-[var(--panel)]">
                <h2 role="status" className="font-semibold text-xl">
                  {status}
                </h2>
                <span className="font-mono text-sm">
                  {fresh
                    ? entries.filter(([, ok]) => ok).length +
                      " / " +
                      entries.length +
                      " healthy"
                    : "Retrying every 5s"}
                </span>
              </div>
              {entries.map(([name, ok]) => (
                <div
                  key={name}
                  className="flex items-center justify-between border-t px-6 py-5"
                >
                  <div>
                    <h3 className="font-medium">{name}</h3>
                    <p className="text-sm mt-1">{details[name]}</p>
                  </div>
                  <span
                    className="text-sm font-medium"
                    style={{
                      color: fresh
                        ? ok
                          ? "var(--good)"
                          : "var(--bad)"
                        : "inherit",
                    }}
                  >
                    {!fresh ? "Unknown" : ok ? "● Healthy" : "● Failed"}
                  </span>
                </div>
              ))}
            </section>
            <footer className="mt-5 space-y-2 text-xs font-mono break-all">
              <p>
                {sample?.correlationId
                  ? "Last probe " + new Date(sample.observedAt).toLocaleString()
                  : "Waiting for API results"}
              </p>
              <p>{sample?.correlationId}</p>
            </footer>
          </div>
        </main>
      </div>
    </div>
  );
}
createRoot(document.getElementById("root")!).render(<App />);
