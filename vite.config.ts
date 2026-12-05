import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'path';

export default defineConfig(({ mode }) => {
  const environment = loadEnv(mode, process.cwd(), '');
  const visualCheck = mode !== 'production' && environment.HTR_DEV_SKIP_ACCESS === '1';
  return {
    plugins: [react()],
    define: {
      __HTR_DEV_VISUAL_CHECK__: JSON.stringify(visualCheck),
    },
    resolve: {
      alias: {
        '@': path.resolve(__dirname, './src'),
      },
    },
    build: {
      outDir: 'dist',
      sourcemap: mode !== 'production',
    },
    server: {
      port: 1420,
      strictPort: true,
    },
    clearScreen: false,
  };
});