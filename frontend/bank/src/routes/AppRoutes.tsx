import { lazy, Suspense, type ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation, useParams } from 'react-router-dom';
import Login from '../features/auth/Login';
import MfaChallenge from '../features/auth/MfaChallenge';
import { DashboardLayout } from '../layouts/DashboardLayout';
import { authService } from '../services/authService';
import type { EnterpriseRoleType } from '../types/api';
import { PrivateRoute } from './PrivateRoute';

const Dashboard = lazy(() => import('../pages/Dashboard'));
const TransactionList = lazy(() => import('../pages/Transactions/TransactionList'));
const AlertList = lazy(() => import('../pages/Alerts/AlertList'));
const BanksPage = lazy(() => import('../pages/BanksPage'));
const BranchesPage = lazy(() => import('../pages/BranchesPage'));
const UserManagementPage = lazy(() => import('../pages/UserManagementPage'));
const TransactionSimulatorPage = lazy(() => import('../pages/TransactionSimulatorPage'));
const CustomersPage = lazy(() => import('../pages/CustomersPage'));
const AccountsPage = lazy(() => import('../pages/AccountsPage'));
const BeneficiariesPage = lazy(() => import('../pages/BeneficiariesPage'));
const SecurityIncidentsPage = lazy(() => import('../pages/SecurityIncidentsPage'));
const NotificationsPage = lazy(() => import('../pages/NotificationsPage'));
const TransactionDetails = lazy(() => import('../features/transactions/TransactionDetails'));
const FraudCasesPage = lazy(() => import('../features/fraud/FraudCasesPage'));
const FraudDetailsPage = lazy(() => import('../features/fraud/FraudDetailsPage'));
const AnalyticsPage = lazy(() => import('../features/analytics/AnalyticsPage'));
const ReportsPage = lazy(() => import('../features/analytics/ReportsPage'));
const AuditLogsPage = lazy(() => import('../pages/AuditLogsPage'));
const MlMonitorPage = lazy(() => import('../pages/MlMonitorPage'));
const Profile = lazy(() => import('../pages/Profile'));
const Settings = lazy(() => import('../pages/Settings'));
const NotFound = lazy(() => import('../pages/NotFound'));
const ForgotPasswordPage = lazy(() => import('../features/auth/ForgotPasswordPage'));

const readRoles: EnterpriseRoleType[] = ['PLATFORM_ADMIN', 'SUPER_ADMIN', 'BANK_ADMIN', 'BRANCH_MANAGER', 'FRAUD_ANALYST', 'RISK_OFFICER', 'AUDITOR'];
const platformRoles: EnterpriseRoleType[] = ['PLATFORM_ADMIN', 'SUPER_ADMIN'];
const adminRoles: EnterpriseRoleType[] = [...platformRoles, 'BANK_ADMIN'];
const reportRoles: EnterpriseRoleType[] = [...adminRoles, 'RISK_OFFICER', 'AUDITOR'];
const auditRoles: EnterpriseRoleType[] = [...adminRoles, 'AUDITOR'];

const legacyRoutes = [
  'banks',
  'branches',
  'users',
  'customers',
  'accounts',
  'beneficiaries',
  'simulator',
  'transactions',
  'fraud-cases',
  'alerts',
  'analytics',
  'reports',
  'audit-logs',
  'ml-monitor',
  'security-incidents',
  'notifications',
  'profile',
  'settings',
];

function PageLoader() {
  return <div className="p-6 text-sm text-slate-500" role="status">Loading page...</div>;
}

function AuthorizedPage({ roles, children }: { roles: EnterpriseRoleType[]; children: ReactNode }) {
  const user = authService.getStoredUser();
  const location = useLocation();

  if (user?.mustChangePassword && location.pathname !== '/dashboard/settings') {
    return <Navigate to="/dashboard/settings?forcePasswordChange=true" replace />;
  }
  if (!user || !user.roles.some((role) => roles.includes(role))) {
    if (location.pathname === '/dashboard') {
      return <div className="p-6 text-sm text-red-700" role="alert">Your account has no dashboard role. Contact an administrator.</div>;
    }
    return <Navigate to="/dashboard" replace />;
  }
  return <Suspense fallback={<PageLoader />}>{children}</Suspense>;
}

const page = (roles: EnterpriseRoleType[], element: ReactNode) => (
  <AuthorizedPage roles={roles}>{element}</AuthorizedPage>
);

function dashboardRoutes() {
  return (
    <>
      <Route index element={page(readRoles, <Dashboard />)} />
      <Route path="banks" element={page(platformRoles, <BanksPage />)} />
      <Route path="branches" element={page(adminRoles, <BranchesPage />)} />
      <Route path="users" element={page(adminRoles, <UserManagementPage />)} />
      <Route path="customers" element={page(readRoles, <CustomersPage />)} />
      <Route path="accounts" element={page(readRoles, <AccountsPage />)} />
      <Route path="beneficiaries" element={page(readRoles, <BeneficiariesPage />)} />
      <Route path="simulator" element={page(adminRoles, <TransactionSimulatorPage />)} />
      <Route path="transactions" element={page(readRoles, <TransactionList />)} />
      <Route path="transactions/:id" element={page(readRoles, <TransactionDetails />)} />
      <Route path="fraud-cases" element={page(readRoles, <FraudCasesPage />)} />
      <Route path="fraud-cases/:id" element={page(readRoles, <FraudDetailsPage />)} />
      <Route path="alerts" element={page(readRoles, <AlertList />)} />
      <Route path="analytics" element={page(readRoles, <AnalyticsPage />)} />
      <Route path="reports" element={page(reportRoles, <ReportsPage />)} />
      <Route path="audit-logs" element={page(auditRoles, <AuditLogsPage />)} />
      <Route path="ml-monitor" element={page(reportRoles, <MlMonitorPage />)} />
      <Route path="security-incidents" element={page(auditRoles, <SecurityIncidentsPage />)} />
      <Route path="notifications" element={page(readRoles, <NotificationsPage />)} />
      <Route path="profile" element={page(readRoles, <Profile />)} />
      <Route path="settings" element={page(readRoles, <Settings />)} />
      <Route path="*" element={<Suspense fallback={<PageLoader />}><NotFound /></Suspense>} />
    </>
  );
}

function LegacyDetailRedirect({ resource }: { resource: 'transactions' | 'fraud-cases' }) {
  const { id } = useParams();
  return <Navigate to={`/dashboard/${resource}${id ? `/${id}` : ''}`} replace />;
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route path="/login/mfa" element={<MfaChallenge />} />
      <Route path="/forgot-password" element={<Suspense fallback={<PageLoader />}><ForgotPasswordPage /></Suspense>} />

      <Route element={<PrivateRoute />}>
        <Route path="/" element={<Navigate to="/dashboard" replace />} />
        <Route path="/dashboard" element={<DashboardLayout />}>
          {dashboardRoutes()}
        </Route>

        {legacyRoutes.map((path) => (
          <Route key={path} path={path} element={<Navigate to={`/dashboard/${path}`} replace />} />
        ))}
        <Route path="transactions/:id" element={<LegacyDetailRedirect resource="transactions" />} />
        <Route path="fraud-cases/:id" element={<LegacyDetailRedirect resource="fraud-cases" />} />
      </Route>
      <Route path="*" element={<Suspense fallback={<PageLoader />}><NotFound /></Suspense>} />
    </Routes>
  );
}
