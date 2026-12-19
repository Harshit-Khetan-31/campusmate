import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode, Suspense, lazy } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { ChalkFilter } from './components/ChalkFilter'
import { Loading } from './components/ui'
import { WakeBanner } from './components/WakeBanner'
import AppShell from './app/AppShell'
import LoginPage from './app/pages/LoginPage'
import TodayPage from './app/pages/TodayPage'
import AttendancePage from './app/pages/AttendancePage'
import PlannerPage from './app/pages/PlannerPage'
import WorkPage from './app/pages/WorkPage'
import DataPage from './app/pages/DataPage'
import WelcomePage from './app/pages/WelcomePage'
import ChatPage from './app/pages/ChatPage'
import './index.css'

// The animated homepage is lazy-loaded so the app pages stay fast (CLAUDE.md rule 8).
const Landing = lazy(() => import('./landing/Landing'))
// The GPA chart library is large, so it loads only when that page opens.
const GpaPage = lazy(() => import('./app/pages/GpaPage'))

const queryClient = new QueryClient({
  defaultOptions: { queries: { staleTime: 30_000, retry: 1, refetchOnWindowFocus: false } },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <ChalkFilter />
      <WakeBanner />
      <BrowserRouter>
        <Suspense fallback={<Loading what="the homepage" />}>
          <Routes>
            <Route path="/" element={<Landing />} />
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<LoginPage register />} />
            <Route path="/app" element={<AppShell />}>
              <Route index element={<TodayPage />} />
              <Route path="attendance" element={<AttendancePage />} />
              <Route path="planner" element={<PlannerPage />} />
              <Route path="work" element={<WorkPage />} />
              <Route path="gpa" element={<GpaPage />} />
              <Route path="chat" element={<ChatPage />} />
              <Route path="data" element={<DataPage />} />
              <Route path="welcome" element={<WelcomePage />} />
            </Route>
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </Suspense>
      </BrowserRouter>
    </QueryClientProvider>
  </StrictMode>,
)
