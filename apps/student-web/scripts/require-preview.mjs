import { env, exit } from 'node:process'

if (env.VERCEL_ENV !== 'preview' || env.VERCEL_TARGET_ENV !== 'preview') {
  console.error('CampusRide integration requires Vercel Preview.')
  exit(1)
}
