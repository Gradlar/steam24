import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
 
// Le proxy évite tout problème de CORS en développement :
// le front appelle /api/... et Vite redirige vers Spring Boot.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      "/api": "http://localhost:8080",
    },
  },
});
 