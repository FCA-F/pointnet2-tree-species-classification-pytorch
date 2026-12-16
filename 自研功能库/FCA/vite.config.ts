import { defineConfig } from 'vite'
import type { Plugin } from 'vite'
import { fileURLToPath, URL } from 'node:url'
import vue from '@vitejs/plugin-vue'
import cesium from 'vite-plugin-cesium';
import AutoImport from 'unplugin-auto-import/vite'

const cesiumPlugin = cesium as unknown as () => Plugin

export default defineConfig({
    plugins: [
        vue(),
        AutoImport({ imports: ['vue', 'vue-router'], dts: 'src/auto-imports.d.ts' }),
        cesiumPlugin(),
    ],
    resolve: {
        alias: {
            '@': fileURLToPath(new URL('./src', import.meta.url)),
            'vue-router/dist/router-CWoNjPRp.mjs': fileURLToPath(new URL('./src/compat/vue-router-internal.ts', import.meta.url)),
        },
    },
});
