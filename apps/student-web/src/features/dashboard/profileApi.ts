import { ApiError } from '../auth/authApi'
export type Profile = { name: string | null; collegeName: string | null; studentNumber: string }
export async function getProfile(signal: AbortSignal): Promise<Profile> {
 const response = await fetch('/api/v1/students/me', { credentials: 'same-origin', cache: 'no-store', signal })
 if (!response.ok) throw new ApiError(response.status)
 return await response.json() as Profile
}
