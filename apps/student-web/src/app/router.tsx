import { createBrowserRouter } from 'react-router-dom'
import { studentPages } from './routes'
import { StudentLayout } from '../layouts/StudentLayout'
import { PublicLayout } from '../layouts/PublicLayout'
import { FoundationPage } from '../pages/FoundationPage'
import { PlaceholderPage } from '../pages/PlaceholderPage'
import { NotFoundPage } from '../pages/NotFoundPage'
import { DigitalBusPassPage } from '../features/pass/DigitalBusPassPage'
import { RouteStopsPage } from '../features/routes/RouteStopsPage'
import { TransportSchedulePage } from '../features/schedule/TransportSchedulePage'
import { DashboardPage } from '../features/dashboard/DashboardPage'
import { LostReportsPage } from '../features/lost-found/LostReportsPage'
import { LostReportDetailPage } from '../features/lost-found/LostReportDetailPage'
import { FeedbackPage } from '../features/feedback/FeedbackPage'
import { ComplaintsPage } from '../features/complaints/ComplaintsPage'
import { ComplaintDetailPage } from '../features/complaints/ComplaintDetailPage'
import { TransportFeesPage } from '../features/fees/TransportFeesPage'
import { NotificationsPage } from '../features/notifications/NotificationsPage'
import { ProfilePage } from '../features/profile/ProfilePage'
import { SettingsPage } from '../features/settings/SettingsPage'
import { MyBusPage } from '../features/my-bus/MyBusPage'
import { ProtectedRoute } from '../features/auth/ProtectedRoute'
import { LoginPage, ForgotPasswordPage, PasswordTokenPage } from '../features/auth/AuthPages'
import { StaffPublicLayout, StaffGuard, StaffLogin, StaffForgot, StaffPassword } from '../features/staff/StaffPages'
import { StaffOverviewPage } from '../features/staff/StaffOverviewPage'
import { StaffAccountPage } from '../features/staff/StaffAccountPage'
import { StaffLayout } from '../layouts/StaffLayout'
import { FleetListPage, FleetDetailPage, FleetCreatePage } from '../features/fleet/FleetPages'
import { AssignmentListPage, AssignmentCreatePage, AssignmentDetailPage } from '../features/staff-assignments/AssignmentPages'
import { RouteListPage, RouteCreatePage, RouteDetailPage } from '../features/staff-routes/RoutePages'
import {ScheduleListPage,ScheduleCreatePage,ScheduleDetailPage,ScheduleEditPage} from '../features/staff-schedules/SchedulePages'
export const routeDefinitions = [
 { path: '/', element: <FoundationPage/> },
 { element:<StaffGuard/>, children:[{element:<StaffLayout/>,children:[{path:'/staff',element:<StaffOverviewPage/>},{path:'/staff/account',element:<StaffAccountPage/>},{path:'/staff/schedules',element:<ScheduleListPage/>},{path:'/staff/schedules/new',element:<ScheduleCreatePage/>},{path:'/staff/schedules/:scheduleId/edit',element:<ScheduleEditPage/>},{path:'/staff/schedules/:scheduleId',element:<ScheduleDetailPage/>},{path:'/staff/assignments',element:<AssignmentListPage/>},{path:'/staff/assignments/new',element:<AssignmentCreatePage/>},{path:'/staff/assignments/:assignmentId',element:<AssignmentDetailPage/>},{path:'/staff/fleet',element:<FleetListPage/>},{path:'/staff/fleet/new',element:<FleetCreatePage/>},{path:'/staff/fleet/:busId',element:<FleetDetailPage/>},{path:'/staff/routes',element:<RouteListPage/>},{path:'/staff/routes/new',element:<RouteCreatePage/>},{path:'/staff/routes/:routeId',element:<RouteDetailPage/>}]}] },
 { element:<StaffPublicLayout/>, children:[{path:'/staff/login',element:<StaffLogin/>},{path:'/staff/activate',element:<StaffPassword kind="activate"/>},{path:'/staff/forgot-password',element:<StaffForgot/>},{path:'/staff/reset-password',element:<StaffPassword kind="reset"/>}] },
 { element: <ProtectedRoute/>, children: [{ element: <StudentLayout/>, children: [...studentPages.map(page => ({ path: page.path, element: page.path === '/profile' ? <ProfilePage/> : page.path === '/settings' ? <SettingsPage/> : page.path === '/lost-found' ? <LostReportsPage/> : page.path === '/feedback' ? <FeedbackPage/> : page.path === '/complaints' ? <ComplaintsPage/> : page.path === '/fees' ? <TransportFeesPage/> : page.path === '/notifications' ? <NotificationsPage/> : page.path === '/my-bus' ? <MyBusPage/> : page.path === '/dashboard' ? <DashboardPage/> : page.path === '/route-stops' ? <RouteStopsPage/> : page.path === '/schedule' ? <TransportSchedulePage/> : page.path === '/bus-pass' ? <DigitalBusPassPage/> : <PlaceholderPage title={page.title} description={page.description}/> })), {path:'/complaints/:reference',element:<ComplaintDetailPage/>}, {path:'/lost-found/:reference',element:<LostReportDetailPage/>}] }] },
 { element: <PublicLayout/>, children: [{ path: '/login', element: <LoginPage/> }, { path: '/forgot-password', element: <ForgotPasswordPage/> }, { path: '/reset-password', element: <PasswordTokenPage kind="reset"/> }, { path: '/activate', element: <PasswordTokenPage kind="activate"/> }, { path: '/verify-email', element: <PlaceholderPage title="Email Verification" description="Email control is verified when an approved account is activated."/> }, { path: '*', element: <NotFoundPage/> }] },
]
export const router = createBrowserRouter(routeDefinitions)
