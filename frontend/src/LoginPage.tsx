import { useEffect, useState } from "react";
import type { HTMLInputAutoCompleteAttribute, HTMLInputTypeAttribute, SubmitEvent } from "react";

import { getLoginMethods, LoginError, useAuth } from "./auth.ts";
import type { LoginMethod } from "./auth.ts";

import './LoginPage.css'

type Field = {
    name : string,          // key sent to the backend
    label : string,
    type : HTMLInputTypeAttribute,
    autoComplete? : HTMLInputAutoCompleteAttribute
}

/**
 * What each login method needs from the user. The backend only knows that a
 * method takes "some fields"; which ones is the client's counterpart of the
 * LoginMethod implementation. A method missing here is listed but not usable.
 */
const LOGIN_FORMS : Record<string, Field[]> = {
    INTERNAL: [
        { name: "nick", label: "Nick", type: "text", autoComplete: "username" },
        { name: "password", label: "Password", type: "password", autoComplete: "current-password" },
    ],
};

export default function LoginPage() {
    const [methods, setMethods] = useState<LoginMethod[] | null>(null);
    const [loadError, setLoadError] = useState<string | null>(null);
    const [selected, setSelected] = useState<string | null>(null);

    useEffect(() => {
        getLoginMethods()
            .then(setMethods)
            .catch(e => setLoadError(String(e.message ?? e)));
    }, []);

    const active = methods?.find(m => m.id === selected) ?? methods?.[0] ?? null;

    return (
        <div id="loginPage">
            <div className="login-card">
                <header className="login-header">
                    <h1>Sign in</h1>
                    <p>Competence assessment system</p>
                </header>

                {loadError && (
                    <div className="login-error" role="alert">
                        Could not reach the server ({loadError}).
                    </div>
                )}
                {!loadError && !methods && <p className="login-muted">Loading…</p>}
                {methods?.length === 0 && (
                    <p className="login-muted">No login methods are configured on the server.</p>
                )}

                {methods && methods.length > 1 && (
                    <div className="login-methods" role="tablist" aria-label="Login method">
                        {methods.map(m => (
                            <button key={m.id} type="button" role="tab"
                                    aria-selected={m.id === active?.id}
                                    onClick={() => setSelected(m.id)}>
                                {m.displayName}
                            </button>
                        ))}
                    </div>
                )}
                {methods?.length === 1 && active && (
                    <p className="login-muted">{active.displayName}</p>
                )}

                {active && <MethodForm key={active.id} method={active} />}
            </div>
        </div>
    );
}

function MethodForm({ method } : { method : LoginMethod }) {
    const { login } = useAuth();
    const fields = LOGIN_FORMS[method.id];

    const [values, setValues] = useState<Record<string, string>>({});
    const [submitting, setSubmitting] = useState(false);
    const [error, setError] = useState<string | null>(null);

    if (!fields) {
        return <p className="login-muted">This login method isn't supported by this client yet.</p>;
    }

    const onSubmit = async (e : SubmitEvent<HTMLFormElement>) => {
        e.preventDefault();
        setSubmitting(true);
        setError(null);
        try {
            await login(method.id, values);
            // AuthProvider now has a session, so App replaces this page
        } catch (err) {
            setError(err instanceof LoginError
                ? err.message
                : "Something went wrong. Try again in a moment.");
            setSubmitting(false);
        }
    };

    return (
        <form className="login-form" onSubmit={onSubmit}>
            {fields.map((f, i) => (
                <div className="login-field" key={f.name}>
                    <label htmlFor={`login-${f.name}`}>{f.label}</label>
                    <input id={`login-${f.name}`} type={f.type} autoComplete={f.autoComplete}
                           required autoFocus={i === 0}
                           value={values[f.name] ?? ""}
                           aria-invalid={!!error}
                           onChange={e => setValues(v => ({ ...v, [f.name]: e.target.value }))} />
                </div>
            ))}

            {error && <div className="login-error" role="alert">{error}</div>}

            <button type="submit" className="login-submit" disabled={submitting}>
                {submitting ? "Signing in…" : "Sign in"}
            </button>
        </form>
    );
}
