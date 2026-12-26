import { createContext, useContext } from "react";

/** The logged-in user, as returned by POST /api/auth/{method}/login. */
export type Session = {
    token : string,      // JWT, sent as "Authorization: Bearer <token>"
    userId : number,
    role : string,       // "student" | "teacher"
    methodId : string,   // login method the user came from
    expiresAt : number   // epoch milliseconds
}

export type LoginMethod = {
    id : string,
    displayName : string
}

export class LoginError extends Error {}

/* ------------------------------------------------------------------ */
/*  Session store: lives outside React so apiFetch can read and clear  */
/*  it; components subscribe through AuthProvider.                     */
/* ------------------------------------------------------------------ */

// sessionStorage: survives a reload, not closing the tab.
// TODO: move to memory + HttpOnly refresh cookie before going beyond the prototype.
const STORAGE_KEY = "session";

function loadSession() : Session | null {
    try {
        const raw = sessionStorage.getItem(STORAGE_KEY);
        if (!raw) return null;
        const s = JSON.parse(raw) as Session;
        if (typeof s?.token !== "string" || typeof s.expiresAt !== "number") return null;
        return s.expiresAt > Date.now() ? s : null;
    } catch {
        return null;
    }
}

let current : Session | null = loadSession();
const listeners = new Set<() => void>();

export function getSession() {
    return current;
}

export function setSession(session : Session | null) {
    current = session;
    if (session) sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    else sessionStorage.removeItem(STORAGE_KEY);
    listeners.forEach(l => l());
}

export function subscribeSession(listener : () => void) {
    listeners.add(listener);
    return () => { listeners.delete(listener); };
}

/* ------------------------------------------------------------------ */
/*  API calls                                                          */
/* ------------------------------------------------------------------ */

/**
 * fetch() for protected endpoints: adds the bearer token and logs the user
 * out when the server rejects it (expired, keys rotated, ...).
 */
export async function apiFetch(input : string, init : RequestInit = {}) {
    const session = getSession();
    if (session && session.expiresAt <= Date.now()) {
        setSession(null);
        throw new Error("Session expired");
    }

    const headers = new Headers(init.headers);
    if (session) headers.set("Authorization", `Bearer ${session.token}`);

    const response = await fetch(input, { ...init, headers });
    if (response.status === 401 && session) setSession(null);
    return response;
}

export async function getLoginMethods() {
    const response = await fetch("/api/auth/methods");
    if (!response.ok) throw new Error(`Fetch failed: ${response.status}`);
    return await response.json() as LoginMethod[];
}

export async function requestLogin(methodId : string, fields : Record<string, string>) : Promise<Session> {
    const response = await fetch(`/api/auth/${encodeURIComponent(methodId)}/login`, {
        method: "POST",
        headers: {
            'Accept': 'application/json',
            'Content-Type': 'application/json'
        },
        body: JSON.stringify(fields)
    });

    if (response.status === 401) {
        const body = await response.json().catch(() => null);
        throw new LoginError(body?.error ?? "Login failed");
    }
    if (!response.ok) throw new Error(`Login request failed: ${response.status}`);

    const r = await response.json() as { token : string, userId : number, role : string, expiresAt : string };
    return {
        token: r.token,
        userId: r.userId,
        role: r.role,
        methodId,
        expiresAt: new Date(r.expiresAt).getTime()
    };
}

/* ------------------------------------------------------------------ */
/*  React access                                                       */
/* ------------------------------------------------------------------ */

export type AuthContextValue = {
    session : Session | null,
    login : (methodId : string, fields : Record<string, string>) => Promise<void>,
    logout : () => void
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth() {
    const ctx = useContext(AuthContext);
    if (!ctx) throw new Error("useAuth must be used inside <AuthProvider>");
    return ctx;
}

/** For pages rendered only after login. */
export function useSession() : Session {
    const { session } = useAuth();
    if (!session) throw new Error("useSession called without a logged-in user");
    return session;
}
