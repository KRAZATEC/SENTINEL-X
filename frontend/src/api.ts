let token = "";
let renewing: Promise<boolean> | undefined;
type Session = { accessToken: string };
export async function authenticate(mode: string, body?: unknown) {
  const res = await fetch("/api/v1/auth/" + mode, {
    method: "POST",
    headers: { "X-Sentinel-Request": "1", "Content-Type": "application/json" },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(30000),
  });
  if (res.ok) {
    token = ((await res.json()) as Session).accessToken;
    return true;
  }
  if (res.status === 401 && mode === "refresh") {
    token = "";
    return false;
  }
  throw failure(res.status);
}
export function refresh() {
  if (!renewing) {
    const run = () => authenticate("refresh");
    renewing = (
      navigator.locks ? navigator.locks.request("sentinel-session", run) : run()
    )
      .then((value) => Boolean(value))
      .finally(() => {
        renewing = undefined;
      });
  }
  return renewing;
}
function failure(code: number) {
  return new Error(
    (
      {
        400: "Check the fields and try again.",
        401: "Email or password is incorrect.",
        403: "Your role does not allow this action.",
        404: "This resource is no longer available.",
        409: "This record already exists or has changed.",
        429: "Too many attempts. Try again in ten minutes.",
      } as Record<number, string>
    )[code] ?? "Service unavailable. Try again shortly.",
  );
}
export async function api<T>(
  path: string,
  org?: string,
  body?: unknown,
  method = body ? "POST" : "GET",
): Promise<T> {
  const headers: Record<string, string> = {
    "X-Sentinel-Request": "1",
    "Content-Type": "application/json",
  };
  if (org) headers["X-Organization-Id"] = org;
  if (method === "POST") headers["Idempotency-Key"] = crypto.randomUUID();
  const send = () =>
    fetch("/api/v1/" + path, {
      method,
      headers: { ...headers, Authorization: "Bearer " + token },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(20000),
    });
  const used = token;
  let res = await send();
  if (res.status === 401) {
    if (used !== token || (await refresh())) res = await send();
    if (res.status === 401) {
      window.dispatchEvent(new Event("expired"));
      throw failure(401);
    }
  }
  if (!res.ok) throw failure(res.status);
  if (path === "auth/logout") token = "";
  return res.status === 204 ? (undefined as T) : res.json();
}
