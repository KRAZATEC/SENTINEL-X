import { Operations } from "./Operations";
import { useEffect, useState, type FormEvent } from "react";
import { api, authenticate, refresh } from "./api";

type Org = { id: string; name: string; role: string };
type Project = {
  id: string;
  name: string;
  environment: string;
  created_at: string;
};
type User = { email: string; id: string };
const errorText = (e: unknown) =>
  e instanceof Error ? e.message : "Request failed";
function SignIn({ done }: { done: () => Promise<void> }) {
  const [register, setRegister] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError("");
    setBusy(true);
    try {
      await authenticate(
        register ? "register" : "login",
        Object.fromEntries(new FormData(e.currentTarget)),
      );
      await done();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="auth surface">
      <aside className="map">
        <svg viewBox="0 0 320 280" aria-hidden="true">
          <defs>
            <radialGradient id="orb">
              <stop stopColor="#519bff" stopOpacity=".45" />
              <stop offset="1" stopColor="#2967ce" stopOpacity=".02" />
            </radialGradient>
          </defs>
          <circle cx="160" cy="140" r="114" fill="url(#orb)" />
          <g stroke="#649ff2" fill="none" strokeWidth=".8">
            {[114, 88, 58, 31].map((r) => (
              <circle
                key={r}
                cx="160"
                cy="140"
                r={r}
                opacity=".5"
                strokeDasharray={r === 88 ? "3 5" : ""}
              />
            ))}
            {[20, 80, 140].map((a) => (
              <ellipse
                key={a}
                cx="160"
                cy="140"
                rx="145"
                ry="52"
                transform={"rotate(" + a + " 160 140)"}
              />
            ))}
          </g>
          <g fill="#a6e5ff">
            {[
              [160, 140],
              [76, 83],
              [236, 110],
              [111, 239],
              [258, 199],
            ].map(([x, y]) => (
              <g key={x}>
                <circle cx={x} cy={y} r="9" opacity=".15" />
                <circle cx={x} cy={y} r="3.5" />
              </g>
            ))}
          </g>
        </svg>
        <div>
          <small>01 / COMMAND</small>
          <h2>Operations workspace</h2>
          <p>Manage projects and check the services behind them.</p>
        </div>
      </aside>
      <form onSubmit={submit}>
        <small>LOCAL ACCOUNT</small>
        <h1>{register ? "Create account" : "Sign in"}</h1>
        <label>
          Email address
          <input
            name="email"
            type="email"
            autoComplete="email"
            required
            maxLength={254}
          />
        </label>
        <label>
          Password
          <input
            required
            name="password"
            type="password"
            autoComplete={register ? "new-password" : "current-password"}
            minLength={12}
            maxLength={72}
          />
        </label>
        {register && (
          <p>Use at least 12 characters and at most 72 UTF-8 bytes.</p>
        )}
        {error && <p role="alert">{error}</p>}
        <button disabled={busy} className="primary">
          {busy ? "Please wait…" : register ? "Create account" : "Sign in"} →
        </button>
        <button
          type="button"
          onClick={() => {
            setError("");
            setRegister(!register);
          }}
        >
          {register ? "Already registered? Sign in" : "Create a local account"}
        </button>
      </form>
    </section>
  );
}

function Projects({ org, user }: { org: Org; user: string }) {
  const [monitor, setMonitor] = useState("");
  const [items, setItems] = useState<Project[]>();
  const [editing, setEditing] = useState<Project | null | undefined>();
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [page, setPage] = useState(0);
  const admin = org.role === "ORG_ADMIN";
  async function load() {
    setError("");
    try {
      setItems(await api<Project[]>("projects?size=12&page=" + page, org.id));
    } catch (e) {
      setError(errorText(e));
    }
  }
  useEffect(() => {
    setItems(undefined);
    void load();
  }, [page]);
  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusy(true);
    try {
      await api(
        editing ? "projects/" + editing.id : "projects",
        org.id,
        Object.fromEntries(new FormData(e.currentTarget)),
        editing ? "PATCH" : "POST",
      );
      setEditing(undefined);
      if (page !== 0) setPage(0);
      else await load();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="surface projects">
      <div className="row">
        <h2>Projects</h2>
        {admin && editing === undefined && (
          <button className="primary" onClick={() => setEditing(null)}>
            + New project
          </button>
        )}
      </div>
      {editing !== undefined && (
        <form className="row" onSubmit={save}>
          <label>
            Project name
            <input
              defaultValue={editing?.name}
              name="name"
              required
              maxLength={100}
            />
          </label>
          <label>
            Environment
            <select name="environment" defaultValue={editing?.environment}>
              {["DEVELOPMENT", "TEST", "STAGING", "PRODUCTION"].map((v) => (
                <option key={v}>{v}</option>
              ))}
            </select>
          </label>
          <button disabled={busy} className="primary">
            Save project
          </button>
          <button type="button" onClick={() => setEditing(undefined)}>
            Cancel
          </button>
        </form>
      )}
      {error && (
        <p role="alert">
          {error} <button onClick={load}>Retry</button>
        </p>
      )}
      {!items && !error && <p>Loading projects…</p>}
      {items?.length === 0 && (
        <p>
          {page
            ? "No more projects."
            : admin
              ? "Create a project to organize your models and incidents."
              : "No projects assigned. Contact your organization admin."}
        </p>
      )}
      {items?.map((item) => (
        <div key={item.id}>
          <div className="row entry">
            <div>
              <strong>{item.name}</strong>
              <p>Created {new Date(item.created_at).toLocaleDateString()}</p>
            </div>
            <small>{item.environment}</small>
            <button
              onClick={() => setMonitor(monitor === item.id ? "" : item.id)}
            >
              {monitor === item.id ? "Close project" : "Open project"}
            </button>
            {admin && (
              <button
                onClick={() => setEditing(item)}
                disabled={editing !== undefined}
              >
                Edit
              </button>
            )}
          </div>
          {monitor === item.id && (
            <Operations
              org={org.id}
              role={org.role}
              user={user}
              project={item.id}
            />
          )}{" "}
        </div>
      ))}
      <div className="row">
        {page > 0 && (
          <button onClick={() => setPage(page - 1)}>Previous</button>
        )}
        {items?.length === 12 && (
          <button onClick={() => setPage(page + 1)}>Next</button>
        )}
      </div>
    </section>
  );
}

export function Workspace() {
  const [me, setMe] = useState<User | null>();
  const [orgs, setOrgs] = useState<Org[]>([]);
  const [selected, setSelected] = useState("");
  const [creating, setCreating] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  async function enter() {
    const user = await api<User>("users/me");
    const list: Org[] = [];
    for (let page = 0; ; page++) {
      const batch = await api<Org[]>("organizations?size=100&page=" + page);
      list.push(...batch);
      if (batch.length < 100) break;
    }
    setMe(user);
    setOrgs(list);
    setSelected(list[0]?.id ?? "");
    setCreating(!list.length);
    setError("");
  }
  async function init() {
    setError("");
    try {
      if (await refresh()) await enter();
      else setMe(null);
    } catch (e) {
      setError(errorText(e));
    }
  }
  useEffect(() => {
    const expired = () => setMe(null);
    window.addEventListener("expired", expired);
    void init();
    return () => window.removeEventListener("expired", expired);
  }, []);
  async function create(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusy(true);
    try {
      const org = await api<Org>(
        "organizations",
        undefined,
        Object.fromEntries(new FormData(e.currentTarget)),
      );
      await enter();
      setSelected(org.id);
      setCreating(false);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  }
  if (me === undefined)
    return (
      <p className="py-12">
        {error || "Checking session…"}{" "}
        {error && <button onClick={init}>Retry</button>}
      </p>
    );
  if (me === null) return <SignIn done={enter} />;
  const org = orgs.find((o) => o.id === selected);
  return (
    <>
      <div className="row mt-10">
        <small>{me.email}</small>
        <button
          onClick={async () => {
            try {
              await api("auth/logout", undefined, {});
              setMe(null);
            } catch (e) {
              setError(errorText(e));
            }
          }}
        >
          Sign out
        </button>
      </div>
      <h1>Workspace</h1>
      {error && <p role="alert">{error}</p>}
      {creating ? (
        <form className="row surface projects" onSubmit={create}>
          <label>
            Organization name
            <input name="name" maxLength={100} required />
          </label>
          <button className="primary" disabled={busy}>
            Create organization
          </button>
          {org && (
            <button type="button" onClick={() => setCreating(false)}>
              Cancel
            </button>
          )}
        </form>
      ) : (
        <div className="row mb-6">
          <label>
            Organization
            <select
              value={selected}
              onChange={(e) => setSelected(e.target.value)}
            >
              {orgs.map((o) => (
                <option key={o.id} value={o.id}>
                  {o.name}
                </option>
              ))}
            </select>
          </label>
          <small>{org?.role.replaceAll("_", " ")}</small>
          <button onClick={() => setCreating(true)}>+ Organization</button>
        </div>
      )}
      {org && !creating && <Projects user={me.id} org={org} key={org.id} />}
    </>
  );
}
