import { Fragment, useCallback, useEffect, useMemo, useState } from "react";
import type { PointerEvent } from "react";
import { useParams } from "react-router-dom";

import { useSession } from "./auth.ts";
import { getCompetenceProgress, getEvidence } from "./profile.ts";
import type { CompetenceEvidence, CompetenceProgress } from "./profile.ts";
import ShareProfile from "./ShareProfile.tsx";

import './ProfilePage.css'

const dateFormat = new Intl.DateTimeFormat("pl-PL", { day: "numeric", month: "short", year: "numeric" });
const shortDateFormat = new Intl.DateTimeFormat("pl-PL", { day: "numeric", month: "short" });

/* ---------------------------------------------------------------- */
/*  Page                                                            */
/* ---------------------------------------------------------------- */

export default function ProfilePage() {
    const params = useParams();
    const session = useSession();
    // /profile shows the logged-in user, /profile/:userId someone else (e.g. for a teacher)
    const userId = params.userId ? Number(params.userId) : session.userId;

    // Remember which user the result belongs to, so switching users shows "loading" again
    const [result, setResult] = useState<
        { userId : number, rows? : CompetenceProgress[], error? : string } | null
    >(null);

    useEffect(() => {
        let cancelled = false;
        getCompetenceProgress(userId)
            .then(rows => { if (!cancelled) setResult({ userId, rows }); })
            .catch(e => { if (!cancelled) setResult({ userId, error: String(e.message ?? e) }); });
        return () => { cancelled = true; };
    }, [userId]);

    const loadEvidence = useCallback((competenceId : number) => getEvidence(userId, competenceId), [userId]);

    const current = result?.userId === userId ? result : null;
    if (current?.error) return <p className="profile-state">Could not load profile: {current.error}</p>;
    if (!current?.rows) return <p className="profile-state">Loading profile…</p>;
    const rows = current.rows;

    const own = userId === session.userId;

    return (
        <div id="profile">
            <header className="profile-header">
                <h1>Student profile</h1>
                <span className="profile-subtitle">User #{userId}</span>
            </header>

            {own && <ShareProfile />}
            {/* only the owner may read the evidence */}
            <ProfileOverview key={userId} rows={rows} loadEvidence={own ? loadEvidence : undefined} showSampleCharts />
        </div>
    );
}

type LoadEvidence = (competenceId : number) => Promise<CompetenceEvidence[]>;

/** The profile's contents, the same for its owner and for a visitor with a link. */
export function ProfileOverview({ rows, loadEvidence, showSampleCharts = false } : {
    rows : CompetenceProgress[],
    loadEvidence? : LoadEvidence,     // without it competences cannot be expanded
    showSampleCharts? : boolean       // charts with made-up data, never for visitors
}) {
    const totalConfirmations = rows.reduce((sum, r) => sum + r.artifactCount, 0);
    const firstDate = rows.length
        ? new Date(Math.min(...rows.map(r => r.firstEvidence.getTime())))
        : null;

    return (
        <>
            <section className="profile-stats">
                <StatTile label="Confirmed competences" value={rows.length} />
                <StatTile label="Confirmations in total" value={totalConfirmations} />
                <StatTile label="First evidence" value={firstDate ? dateFormat.format(firstDate) : "—"} />
            </section>

            {rows.length === 0 ? (
                <p className="profile-state">No competences have been confirmed yet.</p>
            ) : (
                <>
                    <section className="profile-charts">
                        <article className="profile-card">
                            <h2>Competence growth</h2>
                            <p className="profile-caption">
                                Number of distinct competences confirmed over time
                                (date of the first artifact proving each one).
                            </p>
                            <GrowthChart rows={rows} />
                        </article>

                        {showSampleCharts && (
                            <article className="profile-card">
                                <h2>Competence range</h2>
                                <p className="profile-caption">
                                    Distinct competences per area, scaled to the strongest area.
                                </p>
                                <RadarChart axes={SAMPLE_AXES} />
                                <p className="profile-sample-note">
                                    Sample data — the ESCO area mapping is not implemented yet.
                                </p>
                            </article>
                        )}
                    </section>

                    <section className="profile-card">
                        <h2>Competences</h2>
                        <CompetenceTable rows={rows} loadEvidence={loadEvidence} />
                    </section>
                </>
            )}
        </>
    );
}

function StatTile({ label, value } : { label : string, value : string | number }) {
    return (
        <div className="stat-tile">
            <span className="stat-value">{value}</span>
            <span className="stat-label">{label}</span>
        </div>
    );
}

/* ---------------------------------------------------------------- */
/*  Table                                                           */
/* ---------------------------------------------------------------- */

function CompetenceTable({ rows, loadEvidence } : { rows : CompetenceProgress[], loadEvidence? : LoadEvidence }) {
    const [expanded, setExpanded] = useState<number | null>(null);
    const max = Math.max(...rows.map(r => r.artifactCount));

    return (
        <table className="competence-table">
            <thead>
                <tr>
                    <th>Competence</th>
                    <th className="num">Confirmations</th>
                    <th>First evidence</th>
                    <th>Last evidence</th>
                </tr>
            </thead>
            <tbody>
                {rows.map(r => (
                    <Fragment key={r.competenceId}>
                    <tr>
                        <td>
                            {loadEvidence ? (
                                <button className="competence-toggle" aria-expanded={expanded === r.competenceId}
                                        onClick={() => setExpanded(e => e === r.competenceId ? null : r.competenceId)}>
                                    {r.competenceName}
                                </button>
                            ) : r.competenceName}
                        </td>
                        <td className="num">
                            <div className="count-cell">
                                <span className="count-track">
                                    <span className="count-bar" style={{ width: `${(r.artifactCount / max) * 100}%` }} />
                                </span>
                                <span>{r.artifactCount}</span>
                            </div>
                        </td>
                        <td>{dateFormat.format(r.firstEvidence)}</td>
                        <td>{dateFormat.format(r.lastEvidence)}</td>
                    </tr>
                    {loadEvidence && expanded === r.competenceId && (
                        <tr>
                            <td colSpan={4}><EvidenceList competenceId={r.competenceId} load={loadEvidence} /></td>
                        </tr>
                    )}
                    </Fragment>
                ))}
            </tbody>
        </table>
    );
}

/** Justifications of one competence, each with the solution it comes from. */
function EvidenceList({ competenceId, load } : { competenceId : number, load : LoadEvidence }) {
    const [evidence, setEvidence] = useState<CompetenceEvidence[] | null>(null);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        let cancelled = false;
        load(competenceId)
            .then(e => { if (!cancelled) setEvidence(e); })
            .catch(e => { if (!cancelled) setError(String(e.message ?? e)); });
        return () => { cancelled = true; };
    }, [competenceId, load]);

    if (error) return <p className="profile-caption">Could not load evidence: {error}</p>;
    if (!evidence) return <p className="profile-caption">Loading evidence…</p>;

    return (
        <ul className="evidence-list">
            {evidence.map(e => (
                <li key={e.id}>
                    <p>{e.description}</p>
                    <p className="evidence-source">
                        {e.taskTitle ?? "Personal project"} &middot; {dateFormat.format(e.date)}
                    </p>
                    <details>
                        <summary>About this solution</summary>
                        <ul>
                            {e.solutionDescription.split("\n").filter(line => line.trim()).map((line, i) => (
                                <li key={i}>{line}</li>
                            ))}
                        </ul>
                    </details>
                </li>
            ))}
        </ul>
    );
}

/* ---------------------------------------------------------------- */
/*  Helpers shared by charts                                        */
/* ---------------------------------------------------------------- */

/** Converts a pointer position to the SVG's viewBox coordinates. */
function toViewBox(e : PointerEvent<SVGSVGElement>, width : number, height : number) {
    const rect = e.currentTarget.getBoundingClientRect();
    return {
        x: (e.clientX - rect.left) / rect.width * width,
        y: (e.clientY - rect.top) / rect.height * height
    };
}

function niceMax(value : number) {
    if (value <= 4) return Math.max(value, 1);
    const magnitude = 10 ** Math.floor(Math.log10(value));
    for (const step of [1, 2, 2.5, 5, 10]) {
        const candidate = Math.ceil(value / (step * magnitude)) * step * magnitude;
        if (candidate / (step * magnitude) <= 5) return candidate;
    }
    return value;
}

type Tooltip = { left : number, top : number, title : string, value : string } | null;

function ChartTooltip({ tip } : { tip : Tooltip }) {
    if (!tip) return null;
    return (
        <div className="chart-tooltip" style={{ left: `${tip.left}%`, top: `${tip.top}%` }}>
            <span className="chart-tooltip-title">{tip.title}</span>
            <span className="chart-tooltip-value">{tip.value}</span>
        </div>
    );
}

/* ---------------------------------------------------------------- */
/*  Growth chart: cumulative number of competences, step line       */
/* ---------------------------------------------------------------- */

const G_W = 640, G_H = 300;
const G_PAD = { top: 16, right: 20, bottom: 32, left: 40 };
const DAY = 24 * 60 * 60 * 1000;

function GrowthChart({ rows } : { rows : CompetenceProgress[] }) {
    const [hover, setHover] = useState<number | null>(null);

    // One point per day on which at least one new competence appeared
    const points = useMemo(() => {
        const perDay = new Map<number, number>();
        for (const r of rows) {
            const d = new Date(r.firstEvidence);
            d.setHours(0, 0, 0, 0);
            perDay.set(d.getTime(), (perDay.get(d.getTime()) ?? 0) + 1);
        }

        const result : { time : number, added : number, total : number }[] = [];
        for (const [time, added] of [...perDay.entries()].sort((a, b) => a[0] - b[0])) {
            const total = (result.at(-1)?.total ?? 0) + added;
            result.push({ time, added, total });
        }
        return result;
    }, [rows]);

    const minT = points[0].time - DAY;
    const maxT = Math.max(points[points.length - 1].time + DAY, minT + 7 * DAY);
    const yMax = niceMax(points[points.length - 1].total);

    const plotW = G_W - G_PAD.left - G_PAD.right;
    const plotH = G_H - G_PAD.top - G_PAD.bottom;
    const x = (t : number) => G_PAD.left + (t - minT) / (maxT - minT) * plotW;
    const y = (v : number) => G_PAD.top + plotH - v / yMax * plotH;

    // Step-after path starting from zero at the left edge
    let path = `M ${x(minT)} ${y(0)}`;
    for (const p of points) {
        path += ` H ${x(p.time)} V ${y(p.total)}`;
    }
    path += ` H ${x(maxT)}`;
    const area = `${path} V ${y(0)} H ${x(minT)} Z`;

    const yTicks = [0, yMax / 2, yMax].filter((v, i, a) => Number.isInteger(v) && a.indexOf(v) === i);
    const xTicks = [0, 1 / 3, 2 / 3, 1].map(f => minT + f * (maxT - minT));

    const onMove = (e : PointerEvent<SVGSVGElement>) => {
        const { x: px } = toViewBox(e, G_W, G_H);
        let best = 0;
        for (let i = 1; i < points.length; i++) {
            if (Math.abs(x(points[i].time) - px) < Math.abs(x(points[best].time) - px)) best = i;
        }
        setHover(best);
    };

    const hp = hover !== null ? points[hover] : null;
    const tip : Tooltip = hp ? {
        left: x(hp.time) / G_W * 100,
        top: y(hp.total) / G_H * 100,
        title: dateFormat.format(new Date(hp.time)),
        value: `${hp.total} competences (+${hp.added})`
    } : null;

    return (
        <div className="chart">
            <svg viewBox={`0 0 ${G_W} ${G_H}`} role="img"
                 aria-label={`Competence growth: ${points[points.length - 1].total} competences confirmed in total`}
                 onPointerMove={onMove} onPointerLeave={() => setHover(null)}>

                {yTicks.map(v => (
                    <g key={v}>
                        <line className="grid" x1={G_PAD.left} x2={G_W - G_PAD.right} y1={y(v)} y2={y(v)} />
                        <text className="tick" x={G_PAD.left - 8} y={y(v)} textAnchor="end" dominantBaseline="middle">{v}</text>
                    </g>
                ))}
                {xTicks.map(t => (
                    <text key={t} className="tick" x={x(t)} y={G_H - 10} textAnchor="middle">
                        {shortDateFormat.format(new Date(t))}
                    </text>
                ))}

                <path className="growth-area" d={area} />
                <path className="growth-line" d={path} />

                {hp && (
                    <>
                        <line className="crosshair" x1={x(hp.time)} x2={x(hp.time)} y1={G_PAD.top} y2={G_PAD.top + plotH} />
                        <circle className="marker" cx={x(hp.time)} cy={y(hp.total)} r={5} />
                    </>
                )}
            </svg>
            <ChartTooltip tip={tip} />
        </div>
    );
}

/* ---------------------------------------------------------------- */
/*  Radar chart: distinct competences per area                      */
/* ---------------------------------------------------------------- */

export type RadarAxis = { name : string, value : number };

// Sample values until /api/profile/{userId}/areas exists
const SAMPLE_AXES : RadarAxis[] = [
    { name: "Software development", value: 9 },
    { name: "Databases & networks", value: 5 },
    { name: "Data & information", value: 6 },
    { name: "Security & infrastructure", value: 2 },
    { name: "System design", value: 4 },
    { name: "Communication", value: 3 },
    { name: "Management", value: 1 },
    { name: "Transversal skills", value: 4 },
];

const R_W = 520, R_H = 400;
const R_CX = R_W / 2, R_CY = R_H / 2, R_R = 130;

function RadarChart({ axes } : { axes : RadarAxis[] }) {
    const [hover, setHover] = useState<number | null>(null);

    const max = Math.max(...axes.map(a => a.value), 1);
    const angle = (i : number) => -Math.PI / 2 + i / axes.length * 2 * Math.PI;
    const at = (i : number, r : number) => ({
        x: R_CX + Math.cos(angle(i)) * r,
        y: R_CY + Math.sin(angle(i)) * r
    });

    const ring = (f : number) => axes.map((_, i) => {
        const p = at(i, R_R * f);
        return `${p.x},${p.y}`;
    }).join(" ");

    const vertices = axes.map((a, i) => at(i, R_R * a.value / max));
    const polygon = vertices.map(p => `${p.x},${p.y}`).join(" ");

    const hv = hover !== null ? vertices[hover] : null;
    const tip : Tooltip = hv && hover !== null ? {
        left: hv.x / R_W * 100,
        top: hv.y / R_H * 100,
        title: axes[hover].name,
        value: `${axes[hover].value} competences`
    } : null;

    return (
        <div className="chart">
            <svg viewBox={`0 0 ${R_W} ${R_H}`} role="img"
                 aria-label={"Competence range: " + axes.map(a => `${a.name} ${a.value}`).join(", ")}
                 onPointerLeave={() => setHover(null)}>

                {[0.25, 0.5, 0.75, 1].map(f => (
                    <polygon key={f} className="grid" points={ring(f)} />
                ))}
                {axes.map((a, i) => {
                    const end = at(i, R_R);
                    const label = at(i, R_R + 18);
                    const cos = Math.cos(angle(i));
                    const anchor = Math.abs(cos) < 0.2 ? "middle" : cos > 0 ? "start" : "end";
                    return (
                        <g key={a.name}>
                            <line className="grid" x1={R_CX} y1={R_CY} x2={end.x} y2={end.y} />
                            <text className={"axis-label" + (hover === i ? " active" : "")}
                                  x={label.x} y={label.y} textAnchor={anchor} dominantBaseline="middle">
                                {a.name}
                            </text>
                        </g>
                    );
                })}

                <polygon className="radar-area" points={polygon} />

                {vertices.map((p, i) => (
                    <g key={i} onPointerEnter={() => setHover(i)}>
                        {/* invisible hit target larger than the mark */}
                        <circle cx={p.x} cy={p.y} r={14} fill="transparent" />
                        <circle className="marker" cx={p.x} cy={p.y} r={hover === i ? 5 : 4} />
                    </g>
                ))}
            </svg>
            <ChartTooltip tip={tip} />
        </div>
    );
}
