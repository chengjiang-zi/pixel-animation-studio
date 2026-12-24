import {defineConfig} from 'vite';
import vue from '@vitejs/plugin-vue';

export default defineConfig({
  plugins:[vue()],
  server:{proxy:{'/api':process.env.PIXEL_BACKEND_URL || 'http://localhost:8080'}}
});
