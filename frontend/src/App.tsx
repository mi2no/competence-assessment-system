import { BrowserRouter as Router, Routes, Route, Link } from "react-router-dom";
import './App.css'

import Tasks from './tasks.tsx'
import TaskPage from "./TaskPage.tsx";
import NewAssignmentPage from "./NewAssignmentPage.tsx";
import ProfilePage from "./ProfilePage.tsx";

import profile from './assets/profile.svg'
import assignment from './assets/assignment.svg';
import chat from './assets/chat.svg'

function App() {
  return (
    <Router>
      <nav>
        <Link to="/profile" aria-label="Profile">
          <img src={profile} alt=""/>
        </Link>
        <Link to="/" aria-label="Profile">
        <img src={assignment}/>
        </Link>
        <img src={chat}/>
      </nav>
      <main>
        <Routes>
          <Route path="/" element={<Tasks />} />
          <Route path="/task/:id" element={<TaskPage />} />
          <Route path="/create" element={<NewAssignmentPage />} />
          <Route path="/profile" element={<ProfilePage />} />
          <Route path="/profile/:userId" element={<ProfilePage />} />
        </Routes>
      </main>
    </Router>
  )
}

export default App