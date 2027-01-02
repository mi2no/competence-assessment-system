import { useCallback, useEffect, useState, useSyncExternalStore } from "react";

import { ProfileOverview } from "./ProfilePage.tsx";
import { getSharedEvidence, getSharedProfile } from "./profile.ts";
import type { SharedProfile } from "./profile.ts";

const dateFormat = new Intl.DateTimeFormat("pl-PL", { dateStyle: "long" });

function subscribeHash(listener : () => void) {
    window.addEventListener("hashchange", listener);
    return () => window.removeEventListener("hashchange", listener);
}

/** Read-only profile opened with a link (/cv#token), without logging in. */
export default function SharedProfilePage() {
    // opening another link in the same tab changes only the hash and does not reload the page
    const token = useSyncExternalStore(subscribeHash, () => window.location.hash.slice(1));

    const [result, setResult] = useState<
        { token : string, profile? : SharedProfile | null, error? : string } | null
    >(null);

    useEffect(() => {
        let cancelled = false;
        getSharedProfile(token)
            .then(profile => { if (!cancelled) setResult({ token, profile }); })
            .catch(e => { if (!cancelled) setResult({ token, error: String(e.message ?? e) }); });
        return () => { cancelled = true; };
    }, [token]);

    const loadEvidence = useCallback((competenceId : number) => getSharedEvidence(token, competenceId), [token]);

    const current = result?.token === token ? result : null;
    if (!current) return <p className="profile-state">Loading profile…</p>;
    if (current.error) return <p className="profile-state">Could not load profile: {current.error}</p>;
    if (!current.profile) return <p className="profile-state">This link is invalid or has expired.</p>;
    const { nick, expiresAt, competencies } = current.profile;

    return (
        <main className="shared-profile">
            <div id="profile" key={token}>
                <header className="profile-header">
                    <h1>{nick ?? "Student profile"}</h1>
                    <span className="profile-subtitle">Link valid until {dateFormat.format(expiresAt)}</span>
                </header>
                <p className="profile-caption">
                    Competences confirmed automatically in submitted solutions. Select one to see the
                    justification. A competence missing from the list was not found in these solutions,
                    which does not mean the student lacks it.
                </p>
                <ProfileOverview rows={competencies} loadEvidence={loadEvidence} />
            </div>
        </main>
    );
}
