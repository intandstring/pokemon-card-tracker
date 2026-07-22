import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    // 5174, not Vite's default 5173, so this can run alongside the personal-dashboard
    // dev server without either having to be shut down.
    port: 5174,
    strictPort: true,
    // In dev the API lives on the Spring Boot port. In the docker image Spring serves
    // this bundle itself, so both are same-origin and this proxy is not involved.
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
