import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig(({ mode }) => {
  const beta = mode === 'beta'
  return {
    plugins: [
      react(), tailwindcss(),
      ...(beta ? [{
        name: 'campusride-beta-entry',
        transformIndexHtml: {
          order: 'pre' as const,
          handler: (html: string) => html
            .replace('/src/app/main.tsx', '/src/beta/main.tsx')
            .replace('<title>CampusRide</title>', '<title>CampusRide Beta</title>')
            .replace('<meta charset="UTF-8" />', `<meta charset="UTF-8" />
    <meta http-equiv="Content-Security-Policy" content="default-src 'self'; connect-src 'none'; form-action 'none'; object-src 'none'; base-uri 'none'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'" />
    <meta name="robots" content="noindex, nofollow" />`),
        },
      }] : []),
    ],
    build: beta ? { outDir: 'dist-beta' } : undefined,
    server: beta ? undefined : { proxy: { '/api': 'http://localhost:8080' } },
    test: { environment: 'jsdom', setupFiles: ['./src/test-setup.ts'] },
  }
})
