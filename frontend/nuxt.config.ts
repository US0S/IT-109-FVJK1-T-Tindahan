import { config as loadDotenv } from 'dotenv'
import { fileURLToPath } from 'node:url'
import tailwindcss from '@tailwindcss/vite'

loadDotenv({ path: fileURLToPath(new URL('../.env', import.meta.url)) })

export default defineNuxtConfig({
  srcDir: 'app/',
  compatibilityDate: '2025-07-15',
  devtools: { enabled: false },
  css: ['~/assets/css/main.css'],
  routeRules: {
    '/api/**': {
      proxy: 'http://127.0.0.1:3002/api/**'
    }
  },
  runtimeConfig: {
    public: {
      googleClientId: process.env.NUXT_PUBLIC_GOOGLE_CLIENT_ID || ''
    }
  },
  vite: {
    plugins: [tailwindcss()]
  }
})
