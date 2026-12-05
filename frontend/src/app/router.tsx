import { createBrowserRouter, Navigate } from 'react-router';
import { AdminDocumentsPage } from '../pages/AdminDocumentsPage';
import { AdminLayout } from './AdminLayout';
import { ConfirmPromptPage } from '../pages/ConfirmPromptPage';
import { AssignmentsPage } from '../pages/AssignmentsPage';
import { CreateAssignmentPage } from '../pages/CreateAssignmentPage';
import { DashboardPage } from '../pages/DashboardPage';
import { LandingPage } from '../pages/LandingPage';
import { LoginPage } from '../pages/LoginPage';
import { NotFoundPage } from '../pages/NotFoundPage';
import { OnboardingPage } from '../pages/OnboardingPage';
import { PrivacyPage } from '../pages/PrivacyPage';
import { RegisterPage } from '../pages/RegisterPage';
import { RoadmapPage } from '../pages/RoadmapPage';
import { SettingsPage } from '../pages/SettingsPage';
import { StatisticsPage } from '../pages/StatisticsPage';
import { StepPage } from '../pages/StepPage';
import { Layout } from './Layout';
import { RedirectIfAuthenticated, RequireAuth } from './RequireAuth';

export const routes = [
  // Public landing page with its own navigation bar and footer, outside the app layout.
  { path: '/welcome', element: <LandingPage /> },
  // Profile step right after sign-up, full screen and outside the app layout.
  { path: '/onboarding', element: <RequireAuth role="STUDENT" />, children: [{ index: true, element: <OnboardingPage /> }] },
  {
    path: '/admin',
    element: <RequireAuth role="ADMIN" />,
    children: [
      {
        element: <AdminLayout />,
        children: [
          { index: true, element: <Navigate to="/admin/documents" replace /> },
          { path: 'documents', element: <AdminDocumentsPage /> },
        ],
      },
    ],
  },
  {
    element: <Layout />,
    children: [
      {
        element: <RedirectIfAuthenticated />,
        children: [
          { path: '/login', element: <LoginPage /> },
          { path: '/register', element: <RegisterPage /> },
        ],
      },
      { path: '/privacy', element: <PrivacyPage /> },
      {
        element: <RequireAuth role="STUDENT" />,
        children: [
          { path: '/', element: <DashboardPage /> },
          { path: '/assignments', element: <AssignmentsPage /> },
          { path: '/assignments/new', element: <CreateAssignmentPage /> },
          { path: '/assignments/:id/confirm', element: <ConfirmPromptPage /> },
          { path: '/assignments/:id', element: <RoadmapPage /> },
          { path: '/assignments/:id/steps/:stepId', element: <StepPage /> },
          { path: '/statistics', element: <StatisticsPage /> },
          { path: '/settings', element: <SettingsPage /> },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];

export const router = createBrowserRouter(routes);
