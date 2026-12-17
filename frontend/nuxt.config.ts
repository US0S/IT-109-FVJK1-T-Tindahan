import { config as loadDotenv } from 'dotenv'
import { fileURLToPath } from 'node:url'
import tailwindcss from '@tailwindcss/vite'

loadDotenv({ path: fileURLToPath(new URL('../.env', import.meta.url)) })

const objectStorageUrl = process.env.OBJECT_STORAGE_PUBLIC_BASE_URL || process.env.OBJECT_STORAGE_ENDPOINT
const objectStorageUrlParsed = objectStorageUrl ? new URL(objectStorageUrl) : undefined
if (objectStorageUrlParsed && !['http:', 'https:'].includes(objectStorageUrlParsed.protocol)) {
  throw new Error('Object storage URL must use HTTP or HTTPS.')
}
const securityHeaders = {
  'X-Content-Type-Options': 'nosniff',
  'X-Frame-Options': 'DENY',
  'Referrer-Policy': 'strict-origin-when-cross-origin'
}

export default defineNuxtConfig({
  srcDir: 'app/',
  compatibilityDate: '2025-07-15',
  devtools: { enabled: false },
  css: ['~/assets/css/main.css'],
  routeRules: {
    '/**': {
      streaming: false,
      headers: securityHeaders
    },
    '/api/**': {
      proxy: 'http://127.0.0.1:3002/api/**',
      headers: securityHeaders
    }
  },
  runtimeConfig: {
    objectStorageUrl: objectStorageUrl || '',
    public: {
      googleClientId: process.env.NUXT_PUBLIC_GOOGLE_CLIENT_ID || '',
      captchaEnabled: process.env.NUXT_PUBLIC_CAPTCHA_ENABLED || process.env.CAPTCHA_ENABLED || 'false',
      captchaProvider: process.env.NUXT_PUBLIC_CAPTCHA_PROVIDER || process.env.CAPTCHA_PROVIDER || 'google-recaptcha-v2',
      captchaSiteKey: process.env.NUXT_PUBLIC_CAPTCHA_SITE_KEY || process.env.CAPTCHA_SITE_KEY || ''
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
