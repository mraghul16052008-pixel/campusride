import { LayoutDashboard, BusFront, MapPin, Route, CalendarDays, ScanLine, ClipboardCheck, WalletCards, Bell, MessageSquare, Star, Search, UserRound, Settings } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'

export type NavItem = { title: string; path: string; icon: LucideIcon; description: string }
export const navigation: { group: string; items: NavItem[] }[] = [
  { group: 'Overview', items: [
    { title: 'Dashboard', path: '/dashboard', icon: LayoutDashboard, description: 'Your transport overview will appear here.' },
  ] },
  { group: 'Transport', items: [
    { title: 'My Bus', path: '/my-bus', icon: BusFront, description: 'Your assigned bus information will appear here.' },
    { title: 'Live Tracking', path: '/live-tracking', icon: MapPin, description: 'Authorized trip tracking will appear here.' },
    { title: 'Route & Stops', path: '/route-stops', icon: Route, description: 'Your route and stop information will appear here.' },
    { title: 'Transport Schedule', path: '/schedule', icon: CalendarDays, description: 'Your official transport schedule will appear here.' },
    { title: 'Digital Bus Pass', path: '/bus-pass', icon: ScanLine, description: 'Your digital bus pass will appear here.' },
  ] },
  { group: 'Services', items: [
    { title: 'Attendance History', path: '/attendance', icon: ClipboardCheck, description: 'Trusted attendance requires an authorized scanner and an actual-trip source; it is not available yet.' },
    { title: 'Transport Fees', path: '/fees', icon: WalletCards, description: 'View the fee status recorded by your college.' },
    { title: 'Notifications', path: '/notifications', icon: Bell, description: 'Your transport notifications will appear here.' },
    { title: 'Complaints & Support', path: '/complaints', icon: MessageSquare, description: 'Transport support will be available here.' },
    { title: 'Feedback', path: '/feedback', icon: Star, description: 'Transport feedback will be available here.' },
    { title: 'Lost & Found', path: '/lost-found', icon: Search, description: 'Lost and found services will appear here.' },
  ] },
  { group: 'Account', items: [
    { title: 'Profile', path: '/profile', icon: UserRound, description: 'View your college-maintained profile.' },
    { title: 'Settings', path: '/settings', icon: Settings, description: 'Manage account security and accessibility.' },
  ] },
]
export const studentPages = navigation.flatMap(group => group.items)
export const authPages = [
  { title: 'Login', path: '/login' },
  { title: 'Forgot Password', path: '/forgot-password' },
  { title: 'Reset Password', path: '/reset-password' },
  { title: 'Email Verification', path: '/verify-email' },
]
