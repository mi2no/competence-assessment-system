import { useEffect, useSyncExternalStore } from "react";
import type { ReactNode } from "react";

import { AuthContext, getSession, requestLogin, setSession, subscribeSession } from "./auth.ts";

const login = async (methodId : string, fields : Record<string, string>) => {
    setSession(await requestLogin(methodId, fields));
};

const logout = () => setSession(null);

export default function AuthProvider({ children } : { children : ReactNode }) {
    const session = useSyncExternalStore(subscribeSession, getSession);

    // Log out exactly when the token expires, even if no request is made
    useEffect(() => {
        if (!session) return;
        const timer = setTimeout(logout, Math.max(0, session.expiresAt - Date.now()));
        return () => clearTimeout(timer);
    }, [session]);

    return (
        <AuthContext.Provider value={{ session, login, logout }}>
            {children}
        </AuthContext.Provider>
    );
}
