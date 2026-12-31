import { useEffect, useState } from "react";
import type { SubmitEvent } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import Markdown from "react-markdown";
import remarkGfm from "remark-gfm";

import { apiFetch } from "./auth.ts";

import './NewAssignmentPage.css'

type TaskForm = {
    title : string,
    description : string,
    active : string,   // LocalDateTime, "YYYY-MM-DDTHH:mm"
    due : string,
    courseId : number
}

/** The part of GET /api/course/{id} this page needs. */
type CourseInfo = {
    sourceId : string,
    myRole : "STUDENT" | "TEACHER"
}

/** null = not found or not a member (the backend answers 404 for both). */
async function getCourse(courseId : string) : Promise<CourseInfo | null> {
    const response = await apiFetch(`/api/course/${courseId}`);
    if (response.status === 404) return null;
    if (!response.ok) throw new Error(`Fetch failed: ${response.status}`);
    return await response.json() as CourseInfo;
}

type Errors = Partial<Record<"title" | "description" | "active" | "due", string>>;

async function createAssignment(task : TaskForm) {
    const response = await apiFetch("/api/task/create", {
        method: "POST",
        headers: {
            'Accept': 'application/json',
            'Content-Type': 'application/json'
        },
        body: JSON.stringify(task)
    });

    if (response.status === 403) throw new Error("only teachers of this course can add assignments");
    if (!response.ok) throw new Error(`Creation failed: ${response.status}`);
}

/** Formats a date as the value of <input type="datetime-local"> (local time, minute precision). */
function toLocalInput(date : Date) {
    const pad = (n : number) => String(n).padStart(2, "0");
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
         + `T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

function defaultDates() {
    const active = new Date();
    active.setHours(active.getHours() + 1, 0, 0, 0);   // next full hour

    const due = new Date(active);
    due.setDate(due.getDate() + 7);

    return { active: toLocalInput(active), due: toLocalInput(due) };
}

function validate(title : string, description : string, active : string, due : string) : Errors {
    const errors : Errors = {};

    if (!title.trim()) errors.title = "Give the assignment a title.";
    if (!description.trim()) errors.description = "Describe what students should do.";

    if (!active) errors.active = "Choose when the assignment opens.";
    else if (new Date(active) < new Date()) errors.active = "Opening time can't be in the past.";

    if (!due) errors.due = "Choose a due date.";
    else if (active && new Date(due) <= new Date(active)) errors.due = "Due date must be after the opening time.";

    return errors;
}

export default function NewAssignmentPage() {
    const navigate = useNavigate();
    const { id: courseId = "" } = useParams();
    const coursePath = `/course/${courseId}`;

    // The backend checks the role again on submit; this only avoids showing a form that would fail.
    const [course, setCourse] = useState<
        { id : string, info? : CourseInfo | null, error? : string } | null
    >(null);

    useEffect(() => {
        let cancelled = false;
        getCourse(courseId)
            .then(info => { if (!cancelled) setCourse({ id: courseId, info }); })
            .catch(e => { if (!cancelled) setCourse({ id: courseId, error: String(e.message ?? e) }); });
        return () => { cancelled = true; };
    }, [courseId]);

    const [title, setTitle] = useState("");
    const [description, setDescription] = useState("");
    const [dates, setDates] = useState(defaultDates);
    const [minActive] = useState(() => toLocalInput(new Date()));
    const [mode, setMode] = useState<"write" | "preview">("write");

    const [errors, setErrors] = useState<Errors>({});
    const [submitting, setSubmitting] = useState(false);
    const [submitError, setSubmitError] = useState<string | null>(null);

    const onSubmit = async (e : SubmitEvent<HTMLFormElement>) => {
        e.preventDefault();

        const found = validate(title, description, dates.active, dates.due);
        setErrors(found);
        if (Object.keys(found).length > 0) {
            if (found.description) setMode("write");
            return;
        }

        setSubmitting(true);
        setSubmitError(null);
        try {
            await createAssignment({
                title: title.trim(),
                description,
                active: dates.active,
                due: dates.due,
                courseId: Number(courseId)
            });
            navigate(coursePath);
        } catch (err) {
            setSubmitError(err instanceof Error ? err.message : String(err));
            setSubmitting(false);
        }
    };

    const current = course?.id === courseId ? course : null;

    if (!current) return <p className="assignment-state">Loading…</p>;
    if (current.error) return <p className="assignment-state">Could not load the course: {current.error}</p>;
    if (!current.info) return (
        <p className="assignment-state">
            Course not found, or you are not a member. <Link to="/courses">Back to courses</Link>
        </p>
    );
    if (current.info.myRole !== "TEACHER") return (
        <p className="assignment-state">
            Only teachers of this course can add assignments. <Link to={coursePath}>Back to the course</Link>
        </p>
    );

    return (
        <form id="newAssignment" onSubmit={onSubmit} noValidate>
            <Link to={coursePath} className="assignment-back">← {current.info.sourceId}</Link>
            <header className="assignment-header">
                <h1>New assignment</h1>
                <p>Students will see it once it opens. Competencies are matched automatically after creation.</p>
            </header>

            <div className="assignment-card">
                <div className="field">
                    <label htmlFor="title">Title</label>
                    <input id="title" type="text" value={title}
                           placeholder="e.g. REST API for a library system"
                           aria-invalid={!!errors.title}
                           onChange={e => setTitle(e.target.value)} />
                    {errors.title && <span className="field-error">{errors.title}</span>}
                </div>

                <div className="field">
                    <div className="field-label-row">
                        <label htmlFor="description">Description</label>
                        <div className="segmented" role="tablist" aria-label="Description view">
                            <button type="button" role="tab" aria-selected={mode === "write"}
                                    onClick={() => setMode("write")}>Markdown</button>
                            <button type="button" role="tab" aria-selected={mode === "preview"}
                                    onClick={() => setMode("preview")}>Preview</button>
                        </div>
                    </div>

                    {mode === "write" ? (
                        <textarea id="description" value={description}
                                  placeholder={"## Goal\nDescribe the task…\n\n## Requirements\n- …"}
                                  aria-invalid={!!errors.description}
                                  onChange={e => setDescription(e.target.value)} />
                    ) : (
                        <div className="description-preview">
                            {description.trim()
                                ? <div className="markdown">
                                      <Markdown remarkPlugins={[remarkGfm]}>{description}</Markdown>
                                  </div>
                                : <span className="preview-empty">Nothing to preview yet.</span>}
                        </div>
                    )}

                    {errors.description
                        ? <span className="field-error">{errors.description}</span>
                        : <span className="field-hint">Markdown is supported: headings, lists, tables, code blocks.</span>}
                </div>

                <div className="field-row">
                    <div className="field">
                        <label htmlFor="active">Opens</label>
                        <input id="active" type="datetime-local" value={dates.active}
                               min={minActive}
                               aria-invalid={!!errors.active}
                               onChange={e => setDates(d => ({ ...d, active: e.target.value }))} />
                        {errors.active && <span className="field-error">{errors.active}</span>}
                    </div>
                    <div className="field">
                        <label htmlFor="due">Due</label>
                        <input id="due" type="datetime-local" value={dates.due}
                               min={dates.active || undefined}
                               aria-invalid={!!errors.due}
                               onChange={e => setDates(d => ({ ...d, due: e.target.value }))} />
                        {errors.due && <span className="field-error">{errors.due}</span>}
                    </div>
                </div>
            </div>

            {submitError && (
                <div className="submit-error" role="alert">
                    Could not create the assignment ({submitError}). Check the dates and try again.
                </div>
            )}

            <div className="assignment-actions">
                <Link to={coursePath} className="button secondary">Cancel</Link>
                <button type="submit" className="button primary" disabled={submitting}>
                    {submitting ? "Creating…" : "Create assignment"}
                </button>
            </div>
        </form>
    )
}
