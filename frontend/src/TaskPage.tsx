import { useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import Markdown from "react-markdown";
import remarkGfm from "remark-gfm";

import ArtifactView from "./ArtifactView.tsx";

import './TaskPage.css'
import AnalysisView from "./AnalysisView.tsx";
import { apiFetch } from "./auth.ts";

export type Task = {
    id : number,
    title : string,
    description : string,
    creationDate : Date,
    dueDate : Date,
    teacherId : number,
    courseId : number
}

type Artifact = {
    id : number,
    date : Date,
    description : string,
    uuid : string,
    userId : number
}

export type Competence = {
    id : number,
    conceptUri : string,
    name : string,
    skillType : string,
    description : string
}

type TaskCompetence = {
    competence : Competence,
    score : number
}

async function getTask(id : number) {
    const response = await apiFetch(`/api/task/get/${id}`);

    return await response.json().then(t => ({
        ...t,
        creationDate : new Date(t.creationDate),
        dueDate : new Date(t.dueDate)
    } as Task));
}

async function getTaskCompetencies(taskId : number) {
    const response = await apiFetch(`/api/task/competencies/${taskId}`);

    return await response.json() as TaskCompetence[];
}

async function getSolution(taskId : number) {
    const response = await apiFetch(`/api/task/solution/${taskId}`);

    if (!response.ok) return null;

    return await response.json().then(a => ({
        ...a,
        date : new Date(a.date),
    } as Artifact));
}

async function submitSolution(form : HTMLFormElement, taskId : number) {
    const data = new FormData(form);

    const response = await apiFetch(`/api/task/${taskId}/solution/upload`, {
        method: "POST",
        body: data
    });

    if (!response.ok) {
        throw new Error(`Upload failed: ${response.status}`);
    }

    const result = await response;
    console.log(result);
}

export default function TaskPage() {
    const { id } = useParams<{ id : string }>();
    const intId = id ? parseInt(id) : 0;
    const [task, setTask] = useState<Task | null>(null);
    const [taskCompetencies, setTaskCompetencies] = useState<TaskCompetence[]>([]);
    const [uploaded, setUploaded] = useState<boolean>(false);
    const [solution, setSolution] = useState<Artifact | null>(null);

    useEffect(() => {
        if (!id) return;
        
        getTask(intId).then(t => setTask(t));
        getTaskCompetencies(intId).then(tc => setTaskCompetencies(tc));
        getSolution(intId).then(s => setSolution(s));
    }, []);

    useEffect(() => {
        if (!uploaded || !id) return;

        getSolution(intId).then(s => setSolution(s));
    }, [uploaded]);

    if (task === null) return <>Loading</>;

    return (
        <div id="assignmentPage">
            <section id="taskPage">
                <h1>{task.title}</h1>
                <div id="dates">
                    <span>{task.creationDate.toLocaleString()}</span>
                    &middot;
                    <span>{task.dueDate.toLocaleString()}</span>
                </div>
                <div id="content">
                    <ul id="competencies">
                        {taskCompetencies.map(
                            tc => (
                                <span key={tc.competence.id}>{tc.competence.name}</span>
                            )
                        )}
                    </ul>
                    <div className="markdown">
                        <Markdown remarkPlugins={[remarkGfm]}>{task.description}</Markdown>
                    </div>
                    <div className="sectionName">
                        <h3>Solution</h3>
                        {solution !== null && 
                            <>
                            &middot;
                            <span>uploaded on {solution.date.toLocaleString()}</span>
                            </>
                        }
                    </div>
                    {
                        solution == null ? 
                        (
                            <form onSubmit={d => {
                                d.preventDefault();
                                submitSolution(d.target, intId).then(() => setUploaded(true));
                            }}>
                                <input type="file" name="files" multiple required/>
                                <input type="submit"/>
                            </form>
                        )
                        :
                        (
                            <>
                            <ArtifactView uuid={solution.uuid} />
                            </>
                        )
                    }
                </div>
            </section>
            <section id="analysisPage">
                {solution !== null && <AnalysisView artifactId={solution.id}/>}
            </section>
        </div>
    )
}