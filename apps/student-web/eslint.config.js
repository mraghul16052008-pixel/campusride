import js from '@eslint/js'
import tseslint from 'typescript-eslint'
import reactHooks from 'eslint-plugin-react-hooks'
import reactRefresh from 'eslint-plugin-react-refresh'

export default [
  { ignores: ['dist'] },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  { files: ['scripts/require-preview.mjs'], languageOptions: { globals: { console: 'readonly' } } },
  { files: ['api/*.mjs', 'scripts/*.check.mjs'], languageOptions: { globals: { process: 'readonly', fetch: 'readonly', Headers: 'readonly', Request: 'readonly', Response: 'readonly', URL: 'readonly', AbortSignal: 'readonly' } } },
  { files: ['**/*.{ts,tsx}'], plugins: { 'react-hooks': reactHooks, 'react-refresh': reactRefresh }, languageOptions: { globals: { document: 'readonly', fetch: 'readonly', AbortController: 'readonly' } }, rules: { ...reactHooks.configs.recommended.rules, 'react-refresh/only-export-components': ['warn', { allowConstantExport: true }] } },
]
