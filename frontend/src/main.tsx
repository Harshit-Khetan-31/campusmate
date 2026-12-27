import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode, Suspense, lazy } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { keepLastKnown } from './api/lastKnown'
import { ChalkFilter } from './components/ChalkFilter'
import { Loading } from './components/ui'
import { WakeBanner } from './components/WakeBanner'
import { PageErrorBoundary, reloadOnMissingPageFile } from './app/pageFiles'
// Fonts are bundled with the site (no Google Fonts), so they load even on college/hostel networks that block them.
import '@fontsource/cabin-sketch/latin-400.css'
import '@fontsource/cabin-sketch/latin-700.css'
import '@fontsource/kalam/latin-300.css'
import '@fontsource/kalam/latin-400.css'
import '@fontsource/kalam/latin-700.css'
import '@fontsource/inter-tight/latin-400.css'
import '@fontsource/inter-tight/latin-500.css'
import '@fontsource/inter-tight/latin-600.css'
import '@fontsource/inter-tight/latin-700.css'
import './index.css'

// Every page is its own chunk, so the first screen downloads only what it needs (the homepage never loads app code).
const AppShell = lazy(() => import('./app/AppShell'))
const LoginPage = lazy(() => import('./app/pages/LoginPage'))
const TodayPage = lazy(() => import('./app/pages/TodayPage'))
const AttendancePage = lazy(() => import('./app/pages/AttendancePage'))
const PlannerPage = lazy(() => import('./app/pages/PlannerPage'))
const WorkPage = lazy(() => import('./app/pages/WorkPage'))
const DataPage = lazy(() => import('./app/pages/DataPage'))
const WelcomePage = lazy(() => import('./app/pages/WelcomePage'))
const ChatPage = lazy(() => import('./app/pages/ChatPage'))
// The animated homepage is lazy-loaded so the app pages stay fast (CLAUDE.md rule 8).
const Landing = lazy(() => import('./landing/Landing'))
// The GPA chart library is large, so it loads only when that page opens.
const GpaPage = lazy(() => import('./app/pages/GpaPage'))

reloadOnMissingPageFile()

const queryClient = new QueryClient({
  defaultOptions: { queries: { staleTime: 30_000, retry: 1, refetchOnWindowFocus: false } },
})
keepLastKnown(queryClient)

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <ChalkFilter />
      <WakeBanner />
      <BrowserRouter>
        <PageErrorBoundary>
        <Suspense fallback={<Loading what="the page" />}>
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
        </PageErrorBoundary>
      </BrowserRouter>
    </QueryClientProvider>
  </StrictMode>,
)
