import { useEffect, useState } from "react";

import './AnalysisView.css'
import { apiFetch } from "./auth.ts";

type Analysis = {
    id : number,
	description : string[],
	creationDate : Date
}

type EvidenceDTO = {
    description : string,
    competenceId : number,
    competenceName : string
}

type CriteriaEvidenceDTO = {
    met: boolean,
    description: string,
    criteriaId: number,
    criterion: string
}

async function getAnalysis(artifactId : number) {
    const response = await apiFetch(`/api/artifact/${artifactId}/analysis`);

    if (!response.ok) return null;

    return await response.json().then(a => ({
        ...a,
        description : a.description.split('\n'),
        creationDate : new Date(a.creationDate)
    } as Analysis))
}

async function getEvidence(analysisId : number) {
    const response = await apiFetch(`/api/analysis/${analysisId}/evidence`);

    if (!response.ok) return [];

    return await response.json() as EvidenceDTO[];
}

async function getCriteriaEvidence(analysisId : number) {
    const response = await apiFetch(`/api/analysis/${analysisId}/criteria_evidence`);

    if (!response.ok) return [];

    return await response.json() as CriteriaEvidenceDTO[];
}

async function getState(artifactId : number) {
    const response = await apiFetch(`/api/artifact/${artifactId}/state`);

    if (!response.ok) return null;

    const state : string = await response.json();
    return state;
}

export default function AnalysisView({ artifactId } : { artifactId : number }) {
    const [state, setState] = useState<string | null>(null);
    const [analysis, setAnalysis] = useState<Analysis | null>(null);
    const [evidence, setEvidence] = useState<EvidenceDTO[]>([]);
    const [criteriaEvidence, setCriteriaEvidence] = useState<CriteriaEvidenceDTO[]>([]);

    useEffect(() => {
        getState(artifactId).then(s => setState(s));
    }, [artifactId])

    useEffect(() => {
        if (state === "DONE")
            getAnalysis(artifactId).then(a => {
                console.log(a);
                setAnalysis(a);

                if (a !== null) {
                    getEvidence(a.id).then(e => setEvidence(e));
                    getCriteriaEvidence(a.id).then(ce => setCriteriaEvidence(ce));
                }
            });
    }, [state]);

    return (
        <>
            <div className="sectionName">
                <h2>Analysis</h2>
                {state !== null && 
                    <>
                        &middot;
                        {
                            analysis === null ? <span>{state}</span> : <span>done on {analysis.creationDate.toLocaleString()}</span>
                        }
                    </>
                }
            </div>
            <ul id="analysisDescription">
            {
                analysis !== null && 
                analysis.description.map((d, id) => (
                    <li key={id}>{d}</li>
                ))
            }
            </ul>
            <section id="competencies">
                <h3>Competencies</h3>
                <ul>
                {
                    evidence.map(e => (
                        <li className="evidence" key={e.competenceId}>
                            <span>{e.competenceName}</span>
                            {e.description}
                        </li>
                    ))
                }
                </ul>
            </section>
            <section id="criteria">
                <h3>Course criteria</h3>
                <ul>
                {
                    criteriaEvidence.map(e => (
                        <li className="evidence" key={e.criteriaId}>
                            <span>{e.criterion}</span>
                            {e.description}
                        </li>
                    ))
                }
                </ul>
            </section>
        </>
    )
}