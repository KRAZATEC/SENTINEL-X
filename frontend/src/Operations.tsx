import { useState, useEffect, type ReactNode, type FormEvent } from "react";
import { api } from "./api";
import { Monitoring } from "./Monitoring";

type Row = Record<string, any>;
type Fields = Record<string, string | string[]>;
type Submit = (data: Record<string, string>) => Promise<unknown>;
type Context = { org: string; project: string; role: string; user: string };
const pretty = (text: string) => text.replaceAll("_", " ").toLowerCase();
const when = (s: string) => new Date(s).toLocaleString();
const compact = (s: string) => s?.slice(0, 8);
function Form({
  title,
  fields,
  submit,
}: {
  title: string;
  fields: Fields;
  submit: Submit;
}) {
  const [pending, setPending] = useState(false);
  const [status, setStatus] = useState("");
  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = e.currentTarget;
    setPending(true);
    setStatus("");
    try {
      await submit(
        Object.fromEntries(new FormData(form)) as Record<string, string>,
      );
      form.reset();
      setStatus("Saved");
    } catch (err) {
      setStatus(String(err));
    } finally {
      setPending(false);
    }
  }
  return (
    <form onSubmit={save} className="sx-form">
      {Object.entries(fields).map(([key, kind]) => (
        <label key={key}>
          {pretty(key)}
          {Array.isArray(kind) ? (
            <select name={key}>
              {kind.map((v) => (
                <option key={v}>{v}</option>
              ))}
            </select>
          ) : kind === "textarea" ? (
            <textarea name={key} required rows={3} maxLength={4000} />
          ) : (
            <input required name={key} type={kind} />
          )}
        </label>
      ))}
      <button className="primary" disabled={pending}>
        {pending ? "Saving…" : title}
      </button>
      {status && <p role="status">{status}</p>}
    </form>
  );
}

function useLoad<T>(fn: () => Promise<T>, key: string, interval = 0) {
  const [snapshot, setSnapshot] = useState<{ key: string; value: T }>();
  const [error, setError] = useState("");
  const [tick, setTick] = useState(0);
  useEffect(() => {
    let active = true;
    let timer: number;
    async function load() {
      try {
        const value = await fn();
        if (active) {
          setSnapshot({ key, value });
          setError("");
        }
      } catch (err) {
        if (active) setError(String(err));
      } finally {
        if (active && interval) timer = window.setTimeout(load, interval);
      }
    }
    void load();
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [key, tick]);
  return {
    value: snapshot?.key === key ? snapshot.value : undefined,
    error,
    reload: () => setTick((t) => t + 1),
  };
}

function Panel({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="sx-panel">
      <h3>{title}</h3>
      {children}
    </section>
  );
}
function Rows({
  items,
  render,
}: {
  items?: Row[];
  render: (r: Row) => ReactNode;
}) {
  return (
    <>
      {!items ? (
        <p>Loading…</p>
      ) : items.length ? (
        items.map((r, i) => (
          <div key={r.id ?? i} className="sx-row">
            {render(r)}
          </div>
        ))
      ) : (
        <p>No records yet.</p>
      )}
    </>
  );
}
function Inspect({ data }: { data: unknown }) {
  return (
    <details>
      <summary>Inspect record</summary>
      <pre>{JSON.stringify(data, null, 2)}</pre>
    </details>
  );
}

export function Operations(props: Context) {
  const { org, project, role, user } = props;
  const admin = role === "ORG_ADMIN",
    write =
      admin || role === "SECURITY_ANALYST" || role === "INCIDENT_RESPONDER";
  const approve = admin || role === "INCIDENT_RESPONDER";
  const [tab, setTab] = useState("Command");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  const [query, setQuery] = useState("");
  const [incident, setIncident] = useState("");
  const [job, setJob] = useState("");
  const [model, setModel] = useState("");
  const [detail, setDetail] = useState<Row>();
  const [secret, setSecret] = useState("");
  const scope = "?projectId=" + project;
  const get = (p: string) => api<Row[]>(p, org);
  const post = (p: string, v: unknown = {}) => api<Row>(p, org, v);
  const command = useLoad(
    async () => {
      const [cases, runs, actions, models, signals, detections] =
        await Promise.all(
          [
            "incidents",
            "investigations",
            "response/actions",
            "models",
            "telemetry/events",
            "detections",
          ].map((p) => get(p + scope + "&size=100")),
        );
      return { cases, runs, actions, models, signals, detections };
    },
    project,
    15000,
  );
  const data = command.value;
  const other = useLoad(async () => {
    switch (tab) {
      case "Intelligence":
        return get("indicators" + scope);
      case "Knowledge":
        return get("documents" + scope);
      case "Audit":
        return get("audit-logs?size=100");
      case "Governance":
        return get("users?size=100");
      case "Models":
        return model ? get("models/" + model + "/versions?size=100") : [];
      case "Incidents":
        return incident ? get("incidents/" + incident + "/evidence") : [];
      default:
        return [];
    }
  }, [tab, model, incident].join(":"));
  const run = useLoad(
    async () => {
      if (!job) return null;
      const item = await api<Row>("investigations/" + job, org);
      return {
        ...item,
        steps: await get("investigations/" + job + "/steps"),
      } as Row;
    },
    job,
    job && tab === "Cortex" ? 5000 : 0,
  );
  const settings = useLoad(
    async () => (admin ? await api<Row>("ai/policy", org) : null),
    org,
  );
  function reload() {
    command.reload();
    other.reload();
    run.reload();
    settings.reload();
  }
  async function perform(fn: () => Promise<unknown>, note = "Saved") {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await fn();
      setNotice(note);
      reload();
    } catch (e) {
      setError(String(e));
    } finally {
      setBusy(false);
    }
  }
  function move(name: string) {
    setTab(name);
    setError("");
    setNotice("");
    setQuery("");
    setDetail(undefined);
    setSecret("");
  }
  const cases = data?.cases ?? [];
  const active = cases.find((c) => c.id === incident);
  const report = run.value?.report;
  const match = (r: Row) =>
    JSON.stringify(r).toLowerCase().includes(query.toLowerCase());
  const tabs = [
    "Command",
    "Models",
    "Monitoring",
    "Detections",
    "Intelligence",
    "Incidents",
    "Cortex",
    "Knowledge",
    "Response",
    "Integrations",
    ...(admin ? ["Governance", "AI runtime"] : []),
    ...(admin || role === "AUDITOR" ? ["Audit"] : []),
  ];
  const caseRow = (c: Row) => (
    <>
      <div className="row">
        <strong>{c.title}</strong>
        <small>
          {c.severity} · {c.status}
        </small>
      </div>
      <p>
        {when(c.created_at)} · {c.evidence_ids.length} evidence records
      </p>
      <button
        onClick={() => {
          setIncident(c.id);
          move("Incidents");
        }}
      >
        Open case {compact(c.id)} →
      </button>
    </>
  );
  const jobRow = (j: Row) => (
    <button
      onClick={() => {
        setJob(j.id);
        move("Cortex");
      }}
    >
      {j.status} · {j.objective} · {when(j.created_at)}
    </button>
  );
  const roleNames = [
    "AUDITOR",
    "ML_ENGINEER",
    "SECURITY_ANALYST",
    "INCIDENT_RESPONDER",
    "ORG_ADMIN",
  ];
  return (
    <div className="sx-ops">
      <nav aria-label="Project views">
        {tabs.map((t) => (
          <button
            key={t}
            aria-current={tab === t ? "page" : undefined}
            onClick={() => move(t)}
          >
            {t}
          </button>
        ))}
      </nav>
      <div className="row">
        <h2>{tab}</h2>
        <button onClick={reload}>Refresh</button>
      </div>
      {[error, other.error, command.error, run.error, settings.error]
        .filter(Boolean)
        .map((e, i) => (
          <p key={i} role="alert">
            {e}
          </p>
        ))}
      {notice && <p role="status">{notice}</p>}
      {[
        "Incidents",
        "Intelligence",
        "Audit",
        "Models",
        "Detections",
        "Response",
      ].includes(tab) && (
        <input
          aria-label="Filter records"
          placeholder="Filter visible records"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
        />
      )}
      {tab === "Command" && data && (
        <>
          <p>
            Recent project activity · refreshes every 15 seconds · up to 100
            records per category
          </p>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            {Object.entries({
              Models: data.models.length,
              "Active cases": cases.filter((c) =>
                ["OPEN", "INVESTIGATING"].includes(c.status),
              ).length,
              "Drift windows": data.detections.filter(
                (d) => d.state === "DRIFT",
              ).length,
              "Pending reviews": data.actions.filter(
                (a) => a.status === "PENDING" && !a.expired,
              ).length,
            }).map(([k, v]) => (
              <div className="sx-stat" key={k}>
                <p>{k}</p>
                <b>{v}</b>
              </div>
            ))}
          </div>
          <Panel title="Recent incidents">
            <Rows items={cases.slice(0, 5)} render={caseRow} />
          </Panel>
          <Panel title="Investigation timeline">
            <Rows items={data.runs.slice(0, 5)} render={jobRow} />
          </Panel>
        </>
      )}
      {tab === "Models" && (
        <>
          {(admin || role === "ML_ENGINEER") && (
            <Form
              title="Register model"
              fields={{ name: "text", framework: "text" }}
              submit={async (v) => {
                const r = await post("models" + scope, v);
                setModel(r.id);
                reload();
              }}
            />
          )}
          <Rows
            items={data?.models.filter(match)}
            render={(m) => (
              <button
                onClick={() => {
                  setModel(m.id);
                  setSecret("");
                }}
              >
                {m.name} · {m.framework} →
              </button>
            )}
          />
          {model && (
            <Panel
              title={
                "Versions · " +
                (data?.models.find((m) => m.id === model)?.name ??
                  compact(model))
              }
            >
              {(admin || role === "ML_ENGINEER") && (
                <>
                  <p>
                    Input schema example{" "}
                    <code>{'{"amount":"NUMBER","segment":"STRING"}'}</code>
                  </p>
                  <Form
                    title="Add version"
                    fields={{ version: "text", schema: "textarea" }}
                    submit={async (v) => {
                      await post("models/" + model + "/versions", {
                        version: v.version,
                        inputSchema: JSON.parse(v.schema),
                      });
                      other.reload();
                    }}
                  />
                </>
              )}
              <Rows
                items={other.value}
                render={(v) => (
                  <>
                    <strong>{v.version}</strong>{" "}
                    <code>{JSON.stringify(v.input_schema)}</code>
                    <p>{v.id}</p>
                    {(admin || role === "ML_ENGINEER") && (
                      <details>
                        <summary>Upload reference rows</summary>
                        <p>Paste 30–1000 JSON objects as one array.</p>
                        <Form
                          fields={{
                            task: ["classification", "regression"],
                            samples: "textarea",
                          }}
                          title="Save baseline"
                          submit={(x) =>
                            post("versions/" + v.id + "/baselines", {
                              task: x.task,
                              samples: JSON.parse(x.samples),
                            })
                          }
                        />
                      </details>
                    )}
                    {admin && (
                      <>
                        <button
                          disabled={busy}
                          onClick={() =>
                            perform(async () => {
                              const k = await post(
                                "versions/" + v.id + "/keys",
                              );
                              setSecret(k.id + " · " + k.api_key);
                            }, "Key issued. Store the ID and secret securely.")
                          }
                        >
                          Issue ingestion key
                        </button>
                        <Form
                          title="Revoke key"
                          fields={{ key_id: "text" }}
                          submit={async (x) => {
                            await api(
                              "versions/" +
                                v.id +
                                "/keys/" +
                                encodeURIComponent(x.key_id),
                              org,
                              undefined,
                              "DELETE",
                            );
                            setSecret("");
                          }}
                        />
                      </>
                    )}
                  </>
                )}
              />
              {secret && (
                <div>
                  <code>{secret}</code>
                  <button onClick={() => setSecret("")}>Hide</button>
                </div>
              )}
            </Panel>
          )}
        </>
      )}
      {tab === "Monitoring" && <Monitoring org={org} project={project} />}
      {tab === "Detections" && (
        <Panel title="Drift and anomaly explorer">
          <Rows
            items={data?.detections.filter(match)}
            render={(d) => (
              <>
                <p>
                  {when(d.created_at)} · {d.state} · {d.flags} flagged
                </p>
                <button
                  onClick={() =>
                    perform(
                      async () =>
                        setDetail(
                          await api<Row>(
                            "detections/" + d.id + "/explanation",
                            org,
                          ),
                        ),
                      "Explanation loaded",
                    )
                  }
                >
                  Explain {compact(d.id)}
                </button>
              </>
            )}
          />
          {detail && (
            <>
              <h3>Detector evidence</h3>
              <pre>{JSON.stringify(detail, null, 2)}</pre>
            </>
          )}
        </Panel>
      )}
      {tab === "Incidents" && (
        <>
          {write && (
            <Form
              title="Open incident"
              fields={{
                title: "text",
                severity: ["LOW", "MEDIUM", "HIGH", "CRITICAL"],
              }}
              submit={async (v) => {
                const r = await post("incidents" + scope, v);
                setIncident(r.id);
                reload();
              }}
            />
          )}
          {active && (
            <Panel title={active.title}>
              <small>
                {active.severity} · {active.status}
              </small>
              {write && active.status !== "CLOSED" && (
                <>
                  {(active.status === "OPEN"
                    ? ["INVESTIGATING"]
                    : active.status === "INVESTIGATING"
                      ? ["RESOLVED"]
                      : ["CLOSED", "INVESTIGATING"]
                  ).map((status) => (
                    <button
                      disabled={busy}
                      key={status}
                      onClick={() =>
                        perform(() =>
                          api(
                            "incidents/" + incident,
                            org,
                            { status, ownerId: user },
                            "PATCH",
                          ),
                        )
                      }
                    >
                      Move to {pretty(status)}
                    </button>
                  ))}
                  <Form
                    title="Start Cortex"
                    fields={{ objective: "text" }}
                    submit={async (v) => {
                      const j = await post(
                        "incidents/" + incident + "/investigations",
                        v,
                      );
                      setJob(j.id);
                      move("Cortex");
                      reload();
                    }}
                  />
                  <Form
                    title="Propose response"
                    fields={{
                      actionType: [
                        "DIAGNOSTIC",
                        "INTERNAL_TICKET",
                        "MARK_FOR_REVIEW",
                        "MODEL_ROLLBACK_SIMULATION",
                      ],
                      reason: "text",
                    }}
                    submit={async (v) => {
                      await post("response/actions", {
                        ...v,
                        incidentId: incident,
                      });
                      move("Response");
                      reload();
                    }}
                  />
                </>
              )}
              <h3>Evidence</h3>
              <Rows
                items={other.value}
                render={(e) => (
                  <>
                    <p>
                      {e.id} · {e.evidence_type} · {when(e.created_at)}
                    </p>
                    {e.source_ref.startsWith("monitoring/") ? (
                      <button
                        onClick={() =>
                          perform(
                            async () =>
                              setDetail(await api<Row>(e.source_ref, org)),
                            "Evidence loaded",
                          )
                        }
                      >
                        View stored revision
                      </button>
                    ) : (
                      <Inspect
                        data={
                          data?.signals.find(
                            (s) => "events/" + s.id === e.source_ref,
                          ) ?? e
                        }
                      />
                    )}
                  </>
                )}
              />
              {detail && <pre>{JSON.stringify(detail, null, 2)}</pre>}
              <h3>Investigations</h3>
              <Rows
                items={data?.runs.filter((r) => r.incident_id === incident)}
                render={jobRow}
              />
            </Panel>
          )}
          <Rows items={data?.cases.filter(match)} render={caseRow} />
        </>
      )}
      {tab === "Cortex" && (
        <>
          {run.value && (
            <Panel title={run.value.objective}>
              <small>{run.value.status}</small>
              {write && ["RUNNING", "QUEUED"].includes(run.value.status) && (
                <button
                  disabled={busy}
                  onClick={() =>
                    perform(
                      () => post("investigations/" + job + "/cancel"),
                      "Cancelled",
                    )
                  }
                >
                  Cancel investigation
                </button>
              )}
              <Rows
                items={run.value.steps}
                render={(s) => (
                  <p>
                    {when(s.created_at)} · {pretty(s.step)}
                  </p>
                )}
              />
              {report && (
                <>
                  <h3>{report.summary}</h3>
                  <small>
                    {report.provider_metadata.provider}{" "}
                    {report.provider_metadata.model}
                  </small>
                  {report.findings.map((f: Row, i: number) => (
                    <div key={i}>
                      <p>{f.description}</p>
                      <code>{f.evidence_ids.join(", ")}</code>
                    </div>
                  ))}
                  <h3>Possible explanations</h3>
                  {report.hypotheses.map((h: Row, i: number) => (
                    <p key={i}>{h.description}</p>
                  ))}
                  <h3>Missing evidence</h3>
                  <p>{report.missing_evidence.join(" · ")}</p>
                  <h3>References</h3>
                  {report.documents.map((r: Row) => (
                    <p key={r.id}>
                      {r.title} · {r.id}
                    </p>
                  ))}
                  {report.unverified_local_commentary && (
                    <p>
                      Unverified commentary ·{" "}
                      {report.unverified_local_commentary}
                    </p>
                  )}
                  <button
                    onClick={() => {
                      setIncident(report.incident_id);
                      move("Incidents");
                    }}
                  >
                    Review recommendations in case
                  </button>
                  <a
                    className="underline"
                    download={"report-" + job + ".json"}
                    href={
                      "data:application/json;charset=utf-8," +
                      encodeURIComponent(JSON.stringify(report, null, 2))
                    }
                  >
                    Download report
                  </a>
                  <Inspect data={report} />
                </>
              )}
            </Panel>
          )}
          <Rows items={data?.runs} render={jobRow} />
        </>
      )}

      {tab === "Response" && (
        <Panel title="Approvals and execution">
          <p>
            Local effects only. A different responder or administrator must
            approve and execute. Rollbacks are simulations.
          </p>
          <Rows
            items={data?.actions.filter(match)}
            render={(a) => (
              <>
                <div className="row">
                  <strong>{pretty(a.action_type)}</strong>
                  <small>
                    {a.expired && a.status === "PENDING" ? "EXPIRED" : a.status}
                  </small>
                </div>
                <p>
                  {a.reason} · Case {compact(a.incident_id)} · Expected{" "}
                  {a.expected_status}
                </p>
                <p>
                  Expires {when(a.expires_at)} · {a.result}
                </p>
                {write && (
                  <button
                    onClick={() =>
                      perform(
                        async () =>
                          setDetail(
                            await post("response/actions/" + a.id + "/dry-run"),
                          ),
                        "Dry run complete",
                      )
                    }
                  >
                    Dry run
                  </button>
                )}
                {approve &&
                  a.actor_id !== user &&
                  !a.expired &&
                  (a.status === "PENDING"
                    ? ["approve", "reject"]
                    : a.status === "APPROVED"
                      ? ["execute"]
                      : []
                  ).map((op) => (
                    <button
                      className="primary"
                      disabled={busy}
                      key={op}
                      onClick={() =>
                        perform(
                          () => post("response/actions/" + a.id + "/" + op),
                          "Decision recorded",
                        )
                      }
                    >
                      {op}
                    </button>
                  ))}
                <Inspect data={a} />
              </>
            )}
          />
          {detail && <pre>{JSON.stringify(detail, null, 2)}</pre>}
        </Panel>
      )}
      {tab === "Knowledge" && (
        <Panel title="Approved runbooks">
          <p>
            Project documents can be retrieved by Cortex. Personal documents are
            excluded.
          </p>
          {admin && (
            <Form
              title="Index document"
              fields={{
                title: "text",
                content: "textarea",
                visibility: ["Project", "Personal"],
              }}
              submit={async (v) => {
                await post("documents" + scope, {
                  title: v.title,
                  content: v.content,
                  personal: v.visibility === "Personal",
                });
                other.reload();
              }}
            />
          )}
          <Rows
            items={other.value}
            render={(d) => (
              <details>
                <summary>
                  {d.title} · {d.private ? "Personal" : "Project"}
                </summary>
                <pre>{d.content}</pre>
              </details>
            )}
          />
        </Panel>
      )}
      {tab === "Intelligence" && (
        <>
          <Panel title="Indicator snapshots">
            <p>
              Local exact matches at confidence 70 or above open a case while
              the snapshot is current.
            </p>
            {write && (
              <Form
                title="Save indicator"
                fields={{
                  kind: ["DOMAIN", "IP", "HASH", "URL"],
                  indicator: "text",
                  source: "text",
                  confidence: "number",
                  expires: "datetime-local",
                }}
                submit={async (v) => {
                  await post("indicators" + scope, {
                    kind: v.kind,
                    indicator: v.indicator,
                    source: v.source,
                    confidence: Number(v.confidence),
                    expiresAt: new Date(v.expires).toISOString(),
                  });
                  other.reload();
                }}
              />
            )}
            <Rows
              items={other.value?.filter(match)}
              render={(r) => (
                <>
                  <strong>{r.indicator}</strong>
                  <p>
                    {r.kind} · {r.source} · {r.confidence}% ·{" "}
                    {r.stale ? "Stale" : "Current"} · {when(r.retrieved_at)}
                  </p>
                  <Inspect data={r} />
                </>
              )}
            />
          </Panel>
          <Panel title="Approved observations">
            {write && (
              <Form
                title="Record observation"
                fields={{
                  kind: ["DOMAIN", "IP", "HASH", "URL"],
                  indicator: "text",
                  source: "text",
                  detail: "textarea",
                }}
                submit={async (v) => {
                  await post("telemetry/events" + scope, v);
                  command.reload();
                }}
              />
            )}
            <Rows
              items={data?.signals.filter(match)}
              render={(r) => (
                <>
                  <strong>{r.source}</strong>
                  <p>{r.detail}</p>
                  {r.incident_id && (
                    <button
                      onClick={() => {
                        setIncident(r.incident_id);
                        move("Incidents");
                      }}
                    >
                      Review match
                    </button>
                  )}
                </>
              )}
            />
          </Panel>
        </>
      )}
      {tab === "Governance" && admin && (
        <>
          <Panel title="Organization members">
            <Form
              title="Add existing account"
              fields={{ email: "email", role: roleNames }}
              submit={async (v) => {
                await post("users", v);
                other.reload();
              }}
            />
            <Rows
              items={other.value}
              render={(u) => (
                <>
                  <strong>{u.email}</strong> <small>{u.role}</small>
                  {u.id !== user && (
                    <>
                      <Form
                        key={u.role}
                        title="Change role"
                        fields={{
                          role: [
                            u.role,
                            ...roleNames.filter((r) => r !== u.role),
                          ],
                        }}
                        submit={async (v) => {
                          await api("users/" + u.id, org, v, "PATCH");
                          other.reload();
                        }}
                      />
                      {u.role !== "ORG_ADMIN" &&
                        ["PUT", "DELETE"].map((method) => (
                          <button
                            disabled={busy}
                            key={method}
                            onClick={() =>
                              perform(
                                () =>
                                  api(
                                    "projects/" + project + "/members/" + u.id,
                                    org,
                                    undefined,
                                    method,
                                  ),
                                "Grant updated",
                              )
                            }
                          >
                            {method === "PUT"
                              ? "Grant project access"
                              : "Withdraw project access"}
                          </button>
                        ))}
                    </>
                  )}
                </>
              )}
            />
          </Panel>
          {settings.value && (
            <Panel title="Organization policy">
              <button
                disabled={busy}
                onClick={() =>
                  perform(() =>
                    api(
                      "ai/policy",
                      org,
                      {
                        responsesEnabled: !settings.value?.responses_enabled,
                        localSummary: settings.value?.local_summary,
                      },
                      "PUT",
                    ),
                  )
                }
              >
                {settings.value.responses_enabled
                  ? "Disable response execution"
                  : "Enable response execution"}
              </button>
              <button
                disabled={busy}
                onClick={() =>
                  perform(() =>
                    api(
                      "ai/policy",
                      org,
                      {
                        responsesEnabled: settings.value?.responses_enabled,
                        localSummary: !settings.value?.local_summary,
                      },
                      "PUT",
                    ),
                  )
                }
              >
                {settings.value.local_summary
                  ? "Disable local summaries"
                  : "Enable local summaries"}
              </button>
            </Panel>
          )}
        </>
      )}
      {tab === "Audit" && (
        <Panel title="Organization audit history">
          <Rows
            items={other.value?.filter(match)}
            render={(e) => (
              <>
                <strong>{pretty(e.action)}</strong>
                <p>
                  {when(e.occurred_at)} · {e.actor_id ?? "System"}
                </p>
                <Inspect data={e} />
              </>
            )}
          />
        </Panel>
      )}
      {tab === "AI runtime" && admin && (
        <Panel title="Provider availability">
          <p>
            Runtime models and credentials are managed through deployment
            settings. No cloud calls are required for monitoring.
          </p>
          <button
            disabled={busy}
            onClick={() =>
              perform(
                async () => setDetail(await api<Row>("ai/providers", org)),
                "Provider configuration loaded",
              )
            }
          >
            View routing
          </button>
          <button
            disabled={busy}
            onClick={() =>
              perform(
                async () => setDetail(await post("ai/providers/health-check")),
                "Eligible providers checked",
              )
            }
          >
            Check providers
          </button>
          {detail && (
            <pre>
              {Object.keys(detail).length
                ? JSON.stringify(detail, null, 2)
                : "No eligible providers configured."}
            </pre>
          )}
        </Panel>
      )}
      {tab === "Integrations" && (
        <Panel title="Local service connections">
          <p>
            Run authenticated ingestion through the Python SDK using a version
            key issued under Models. An external notification destination is not
            required.
          </p>
          <button
            disabled={busy}
            onClick={() =>
              perform(
                async () => setDetail(await api<Row>("system/status")),
                "Current dependency snapshot",
              )
            }
          >
            Check connections
          </button>
          {detail && <pre>{JSON.stringify(detail, null, 2)}</pre>}
        </Panel>
      )}
    </div>
  );
}
