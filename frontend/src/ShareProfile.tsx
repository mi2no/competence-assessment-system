import { useEffect, useState } from "react";

import { createShare, getShares, revokeShare, shareUrl } from "./profile.ts";
import type { ProfileShare } from "./profile.ts";

const dateFormat = new Intl.DateTimeFormat("pl-PL", { dateStyle: "medium", timeStyle: "short" });

/** Lets the user create and revoke links to their own profile. */
export default function ShareProfile() {
    const [shares, setShares] = useState<ProfileShare[]>([]);
    const [created, setCreated] = useState<{ id : string, url : string } | null>(null);
    const [copied, setCopied] = useState(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        let cancelled = false;
        getShares()
            .then(s => { if (!cancelled) setShares(s); })
            .catch(e => { if (!cancelled) setError(String(e.message ?? e)); });
        return () => { cancelled = true; };
    }, []);

    const run = async (action : () => Promise<void>) => {
        setBusy(true);
        setError(null);
        try {
            await action();
        } catch (e) {
            setError(e instanceof Error ? e.message : String(e));
        } finally {
            setBusy(false);
        }
    };

    const create = () => run(async () => {
        const { token, share } = await createShare();
        setShares(s => [share, ...s]);
        setCreated({ id: share.id, url: shareUrl(token) });
        setCopied(false);
    });

    const revoke = (id : string) => run(async () => {
        await revokeShare(id);
        setShares(s => s.filter(share => share.id !== id));
        setCreated(c => c?.id === id ? null : c);
    });

    const copy = (url : string) => run(async () => {
        await navigator.clipboard.writeText(url);
        setCopied(true);
    });

    return (
        <section className="profile-card">
            <h2>Share profile</h2>
            <p className="profile-caption">
                Anyone with the link can see your nick, competences, their justifications, task titles
                and descriptions of your solutions, without logging in. Source code and course criteria
                are not shared.
            </p>

            <button className="share-button" onClick={create} disabled={busy}>Create link</button>
            {error && <p role="alert" className="profile-caption">Something went wrong: {error}</p>}

            {created && (
                <div className="share-created">
                    <p>Copy the link now, it will not be shown again.</p>
                    <div className="share-row">
                        <input readOnly value={created.url} aria-label="Profile link"
                               onFocus={e => e.currentTarget.select()} />
                        <button className="share-button" onClick={() => copy(created.url)}>
                            {copied ? "Copied" : "Copy"}
                        </button>
                        <a href={created.url} target="_blank" rel="noreferrer">Preview</a>
                    </div>
                </div>
            )}

            {shares.length > 0 && (
                <ul className="share-list">
                    {shares.map(s => (
                        <li key={s.id} className="share-row">
                            <span>
                                Link valid until {dateFormat.format(s.expiresAt)}
                                {s.id === created?.id && " (just created)"}
                            </span>
                            <button className="share-button" onClick={() => revoke(s.id)} disabled={busy}>Revoke</button>
                        </li>
                    ))}
                </ul>
            )}
        </section>
    );
}
