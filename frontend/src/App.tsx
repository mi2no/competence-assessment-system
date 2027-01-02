import { BrowserRouter as Router, Routes, Route, Link } from "react-router-dom";
import './App.css'

import { useAuth } from "./auth.ts";
import AuthProvider from "./AuthProvider.tsx";
import LoginPage from "./LoginPage.tsx";
import Tasks from './tasks.tsx'
import TaskPage from "./TaskPage.tsx";
import NewAssignmentPage from "./NewAssignmentPage.tsx";
import ProfilePage from "./ProfilePage.tsx";
import SharedProfilePage from "./SharedProfilePage.tsx";
import { SHARED_PROFILE_PATH } from "./profile.ts";
import CoursesPage from "./CoursesPage.tsx";
import CoursePage from "./CoursePage.tsx";

import profile from './assets/profile.svg'
import assignment from './assets/assignment.svg';
import course from './assets/course.svg';
import chat from './assets/chat.svg'

function Shell() {
  const { session, logout } = useAuth();

  if (!session) return <LoginPage />;

  return (
    <Router>
      <nav>
        <Link to="/profile" aria-label="Profile">
          <img src={profile} alt=""/>
        </Link>
        <Link to="/" aria-label="Assignments">
          <img src={assignment} alt=""/>
        </Link>
        <Link to="/courses" aria-label="Courses">
          <img src={course} alt=""/>
        </Link>
        <img src={chat} alt=""/>

        <button className="nav-logout" onClick={logout}
                aria-label="Log out" title={`Log out (user #${session.userId})`}>
          <svg viewBox="0 0 24 24" width="26" height="26" fill="none" stroke="currentColor"
               strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
            <path d="M16 17l5-5-5-5" />
            <path d="M21 12H9" />
          </svg>
        </button>
      </nav>
      <main>
        <Routes>
          <Route path="/" element={<Tasks />} />
          <Route path="/task/:id" element={<TaskPage />} />
          <Route path="/courses" element={<CoursesPage />} />
          <Route path="/course/:id" element={<CoursePage />} />
          <Route path="/course/:id/create" element={<NewAssignmentPage />} />
          <Route path="/profile" element={<ProfilePage />} />
          <Route path="/profile/:userId" element={<ProfilePage />} />
        </Routes>
      </main>
    </Router>
  )
}

function App() {
  // for visitors without an account, so outside the login and the navigation
  if (window.location.pathname === SHARED_PROFILE_PATH) return <SharedProfilePage />;

  return (
    <AuthProvider>
      <Shell />
    </AuthProvider>
  )
}

export default App
