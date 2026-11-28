import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173, // port autorisé par le CORS du backend (CORS_ORIGINS)
  },
  test: {
    environment: "jsdom",
    setupFiles: "./src/test/setup.js",
  },
});
