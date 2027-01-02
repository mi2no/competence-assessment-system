import { apiFetch } from "./auth.ts";

export type CompetenceProgress = {
    competenceId : number,
    competenceName : string,
    artifactCount : number,
    firstEvidence : Date,
    lastEvidence : Date
}

/** Why a competence was confirmed in one solution. */
export type CompetenceEvidence = {
    id : number,
    description : string,
    taskTitle : string | null,     // null for a personal project
    date : Date,
    solutionDescription : string   // one observation per line
}

/** An active link to the profile. The id does not open it, only the token does. */
export type ProfileShare = {
    id : string,
    expiresAt : Date
}

export type SharedProfile = {
    nick : string | null,
    expiresAt : Date,
    competencies : CompetenceProgress[]
}

async function json(response : Response) {
    if (!response.ok) throw new Error(`Request failed: ${response.status}`);
    return await response.json();
}

const toProgress = (r : any) : CompetenceProgress => ({
    ...r,
    firstEvidence : new Date(r.firstEvidence),
    lastEvidence : new Date(r.lastEvidence)
});

const toEvidence = (r : any) : CompetenceEvidence => ({ ...r, date : new Date(r.date) });

const toShare = (r : any) : ProfileShare => ({ ...r, expiresAt : new Date(r.expiresAt) });

/* ------------------------------------------------------------------ */
/*  Logged-in user                                                     */
/* ------------------------------------------------------------------ */

export async function getCompetenceProgress(userId : number) : Promise<CompetenceProgress[]> {
    return (await json(await apiFetch(`/api/profile/${userId}/competencies`))).map(toProgress);
}

/** Works only for the user's own profile. */
export async function getEvidence(userId : number, competenceId : number) : Promise<CompetenceEvidence[]> {
    return (await json(await apiFetch(`/api/profile/${userId}/competencies/${competenceId}/evidence`))).map(toEvidence);
}

export async function getShares() : Promise<ProfileShare[]> {
    return (await json(await apiFetch("/api/share"))).map(toShare);
}

/** The token is not stored on the server, so this is the only chance to show it. */
export async function createShare() : Promise<{ token : string, share : ProfileShare }> {
    const r = await json(await apiFetch("/api/share", { method: "POST" }));
    return { token: r.token, share: toShare(r.share) };
}

export async function revokeShare(id : string) {
    const response = await apiFetch(`/api/share/${id}`, { method: "DELETE" });
    if (!response.ok) throw new Error(`Request failed: ${response.status}`);
}

/* ------------------------------------------------------------------ */
/*  Visitor with a link                                                */
/* ------------------------------------------------------------------ */

export const SHARED_PROFILE_PATH = "/cv";

/** The token goes after "#": browsers do not send that part, so it stays out of server logs. */
export function shareUrl(token : string) {
    return `${window.location.origin}${SHARED_PROFILE_PATH}#${token}`;
}

// plain fetch, not apiFetch: a visitor has no session, and a user previewing
// their own link should see exactly what the visitor sees
function sharedFetch(path : string, token : string) {
    return fetch(`/api/shared${path}`, { headers: { "X-Share-Token": token } });
}

/** null if the link is invalid, expired or revoked. */
export async function getSharedProfile(token : string) : Promise<SharedProfile | null> {
    const response = await sharedFetch("/profile", token);
    if (response.status === 404) return null;

    const r = await json(response);
    return { ...r, expiresAt: new Date(r.expiresAt), competencies: r.competencies.map(toProgress) };
}

export async function getSharedEvidence(token : string, competenceId : number) : Promise<CompetenceEvidence[]> {
    return (await json(await sharedFetch(`/competencies/${competenceId}/evidence`, token))).map(toEvidence);
}
