import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import "./CoursesPage.css";

import { apiFetch } from "./auth.ts";

/** One row of GET /api/course/mine. */
type MyCourse = {
    id : number,
    sourceId : string,      // course id in its source, e.g. a USOS course code
    source : string,        // source the course comes from (= source_type.name)
    role : "STUDENT" | "TEACHER",
    taskCount : number
}

async function getMyCourses() : Promise<MyCourse[]> {
    const response = await apiFetch("/api/course/mine");
    if (!response.ok) throw new Error(`Fetch failed: ${response.status}`);
    return await response.json() as MyCourse[];
}

const ROLE_LABEL : Record<MyCourse["role"], string> = {
    STUDENT: "Student",
    TEACHER: "Teacher"
};

export default function CoursesPage() {
    const [result, setResult] = useState<{ courses? : MyCourse[], error? : string } | null>(null);

    useEffect(() => {
        let cancelled = false;
        getMyCourses()
            .then(courses => { if (!cancelled) setResult({ courses }); })
            .catch(e => { if (!cancelled) setResult({ error: String(e.message ?? e) }); });
        return () => { cancelled = true; };
    }, []);

    return (
        <div id="courses">
            <header className="courses-header">
                <h1>Courses</h1>
                {result?.courses && (
                    <span className="courses-subtitle">
                        {result.courses.length} {result.courses.length === 1 ? "course" : "courses"}
                    </span>
                )}
            </header>

            {result === null && <p className="courses-state">Loading…</p>}
            {result?.error && <p className="courses-state">Could not load courses: {result.error}</p>}
            {result?.courses?.length === 0 && (
                <p className="courses-state">You are not a member of any course yet.</p>
            )}

            {result?.courses && result.courses.length > 0 && (
                <ul className="course-list">
                    {result.courses.map(course => (
                        <li key={course.id}>
                            <Link to={`/course/${course.id}`} className="course-card">
                                <div className="course-card-top">
                                    <h2>{course.sourceId}</h2>
                                    <span className={`course-role course-role-${course.role.toLowerCase()}`}>
                                        {ROLE_LABEL[course.role]}
                                    </span>
                                </div>
                                <div className="course-meta">
                                    <span>{course.taskCount} {course.taskCount === 1 ? "assignment" : "assignments"}</span>
                                    <span className="course-source">{course.source}</span>
                                </div>
                            </Link>
                        </li>
                    ))}
                </ul>
            )}
        </div>
    );
}
