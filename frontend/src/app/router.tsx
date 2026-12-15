import { createBrowserRouter, Navigate } from 'react-router';
import { AdminDocumentsPage } from '../pages/library/AdminDocumentsPage';
import { AdminLayout } from './AdminLayout';
import { TeacherLayout } from './TeacherLayout';
import { ClassesPage } from '../pages/classes/ClassesPage';
import { ClassworkDetailPage, ClassworkListPage } from '../pages/classwork/ClassworkPage';
import { TeacherAssignmentsPage, TeacherClassworkPage } from '../pages/classwork/TeacherClassworkPage';
import { TeacherClassesPage } from '../pages/classes/TeacherClassesPage';
import { AdminFeedbackPage } from '../pages/feedback/AdminFeedbackPage';
import { TeacherFeedbackPage } from '../pages/feedback/TeacherFeedbackPage';
import { TeacherSchedulePage } from '../pages/schedule/TeacherSchedulePage';
import { ConfirmPromptPage } from '../pages/assignments/ConfirmPromptPage';
import { AssignmentsPage } from '../pages/assignments/AssignmentsPage';
import { CreateAssignmentPage } from '../pages/assignments/CreateAssignmentPage';
import { DashboardPage } from '../pages/chat/DashboardPage';
import { LandingPage } from '../pages/common/LandingPage';
import { LoginPage } from '../pages/auth/LoginPage';
import { NotFoundPage } from '../pages/common/NotFoundPage';
import { OnboardingPage } from '../pages/auth/OnboardingPage';
import { PrivacyPage } from '../pages/common/PrivacyPage';
import { RegisterPage } from '../pages/auth/RegisterPage';
import { RoadmapPage } from '../pages/roadmaps/RoadmapPage';
import { SettingsPage } from '../pages/auth/SettingsPage';
import { StatisticsPage } from '../pages/statistics/StatisticsPage';
import { StepPage } from '../pages/roadmaps/StepPage';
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
          { path: 'feedback', element: <AdminFeedbackPage /> },
        ],
      },
    ],
  },
  {
    path: '/teacher',
    element: <RequireAuth role="TEACHER" />,
    children: [
      {
        element: <TeacherLayout />,
        children: [
          { index: true, element: <Navigate to="/teacher/classes" replace /> },
          { path: 'classes', element: <TeacherClassesPage /> },
          { path: 'classes/:classId', element: <TeacherClassworkPage /> },
          { path: 'assignments', element: <TeacherAssignmentsPage /> },
          { path: 'schedule', element: <TeacherSchedulePage /> },
          { path: 'feedback', element: <TeacherFeedbackPage /> },
        ],
      },
    ],
  },
  // Sign-in and sign-up are full-screen, outside the app layout.
  {
    element: <RedirectIfAuthenticated />,
    children: [
      { path: '/login', element: <LoginPage /> },
      { path: '/register', element: <RegisterPage /> },
    ],
  },
  {
    element: <Layout />,
    children: [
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
          { path: '/classes', element: <ClassesPage /> },
          { path: '/classwork', element: <ClassworkListPage /> },
          { path: '/classwork/:id', element: <ClassworkDetailPage /> },
          { path: '/settings', element: <SettingsPage /> },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];

export const router = createBrowserRouter(routes);
