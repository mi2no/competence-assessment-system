import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import "./CoursesPage.css";
import "./CoursePage.css";

import { apiFetch } from "./auth.ts";

type Role = "STUDENT" | "TEACHER";

/** GET /api/course/{id} */
type Course = {
    id : number,
    sourceId : string,
    source : string,
    myRole : Role
}

/** GET /api/course/{id}/members */
type Member = {
    userId : number,
    nick : string | null,   // null if the user's source has no data for them
    role : Role
}

/** GET /api/course/{id}/criteria */
type Criterion = {
    id : number,
    criterion : string,
    grade : number,
    artifact : boolean
}

/** GET /api/course/{id}/tasks */
type CourseTask = {
    id : number,
    title : string,
    creationDate : string,
    dueDate : string
}

type CourseData = {
    course : Course,
    members : Member[],
    criteria : Criterion[],
    tasks : CourseTask[]
}

class NotFound extends Error {}

async function getJson<T>(url : string) : Promise<T> {
    const response = await apiFetch(url);
    if (response.status === 404) throw new NotFound();
    if (!response.ok) throw new Error(`Fetch failed: ${response.status}`);
    return await response.json() as T;
}

async function getCourseData(id : string) : Promise<CourseData> {
    const [course, members, criteria, tasks] = await Promise.all([
        getJson<Course>(`/api/course/${id}`),
        getJson<Member[]>(`/api/course/${id}/members`),
        getJson<Criterion[]>(`/api/course/${id}/criteria`),
        getJson<CourseTask[]>(`/api/course/${id}/tasks`)
    ]);
    return { course, members, criteria, tasks };
}

const ROLE_LABEL : Record<Role, string> = {
    STUDENT: "Student",
    TEACHER: "Teacher"
};

const dateFormat = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" });

function RoleBadge({ role } : { role : Role }) {
    return <span className={`course-role course-role-${role.toLowerCase()}`}>{ROLE_LABEL[role]}</span>;
}

export default function CoursePage() {
    const { id = "" } = useParams();
    const [now] = useState(() => Date.now());   // read once: render must stay pure

    // Remember which course the result belongs to, so switching courses shows "loading" again
    const [result, setResult] = useState<
        { id : string, data? : CourseData, error? : string, notFound? : boolean } | null
    >(null);

    useEffect(() => {
        let cancelled = false;
        getCourseData(id)
            .then(data => { if (!cancelled) setResult({ id, data }); })
            .catch(e => {
                if (cancelled) return;
                if (e instanceof NotFound) setResult({ id, notFound: true });
                else setResult({ id, error: String(e.message ?? e) });
            });
        return () => { cancelled = true; };
    }, [id]);

    const current = result?.id === id ? result : null;

    if (!current) return <p className="courses-state">Loading…</p>;
    if (current.notFound) return (
        <p className="courses-state">
            Course not found, or you are not a member. <Link to="/courses">Back to courses</Link>
        </p>
    );
    if (current.error || !current.data) return <p className="courses-state">Could not load course: {current.error}</p>;

    const { course, members, criteria, tasks } = current.data;
    const teachers = members.filter(m => m.role === "TEACHER");
    const students = members.filter(m => m.role === "STUDENT");

    return (
        <div id="course">
            <Link to="/courses" className="course-back">← Courses</Link>

            <header className="course-header">
                <div className="course-title">
                    <h1>{course.sourceId}</h1>
                    <RoleBadge role={course.myRole} />
                </div>
                <span className="course-source">{course.source}</span>
            </header>

            <div className="course-stats">
                <div className="course-stat"><strong>{tasks.length}</strong><span>assignments</span></div>
                <div className="course-stat"><strong>{criteria.length}</strong><span>criteria</span></div>
                <div className="course-stat"><strong>{teachers.length}</strong><span>teachers</span></div>
                <div className="course-stat"><strong>{students.length}</strong><span>students</span></div>
            </div>

            <div className="course-columns">
                <div className="course-column">
                    <section className="course-section">
                        <div className="course-section-head">
                            <h2>Assignments</h2>
                            {course.myRole === "TEACHER" && (
                                <Link to={`/course/${course.id}/create`} className="course-add">+ New assignment</Link>
                            )}
                        </div>
                        {tasks.length === 0
                            ? <p className="course-empty">No assignments yet.</p>
                            : (
                                <ul className="course-tasks">
                                    {tasks.map(task => {
                                        const due = new Date(task.dueDate);
                                        const overdue = due.getTime() < now;
                                        return (
                                            <li key={task.id}>
                                                <Link to={`/task/${task.id}`} className="course-task">
                                                    <span className="course-task-title">{task.title}</span>
                                                    <span className={overdue ? "course-task-due overdue" : "course-task-due"}>
                                                        {overdue ? "Closed " : "Due "}{dateFormat.format(due)}
                                                    </span>
                                                </Link>
                                            </li>
                                        );
                                    })}
                                </ul>
                            )}
                    </section>

                    <section className="course-section">
                        <h2>Assessment criteria</h2>
                        {criteria.length === 0
                            ? <p className="course-empty">No assessment criteria.</p>
                            : (
                                <ul className="course-criteria">
                                    {criteria.map(c => (
                                        <li key={c.id}>
                                            <span className="criterion-grade">{c.grade.toFixed(1)}</span>
                                            <span className="criterion-text">{c.criterion}</span>
                                            {c.artifact && <span className="criterion-tag">artifact</span>}
                                        </li>
                                    ))}
                                </ul>
                            )}
                    </section>
                </div>

                <section className="course-section">
                    <h2>Members</h2>
                    {members.length === 0
                        ? <p className="course-empty">No members.</p>
                        : (
                            <ul className="course-members">
                                {members.map(m => (
                                    <li key={m.userId}>
                                        <span className={m.nick ? "member-nick" : "member-nick missing"}>
                                            {m.nick ?? `User #${m.userId}`}
                                        </span>
                                        <RoleBadge role={m.role} />
                                    </li>
                                ))}
                            </ul>
                        )}
                </section>
            </div>
        </div>
    );
}
