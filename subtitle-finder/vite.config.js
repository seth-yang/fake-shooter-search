import {defineConfig} from 'vite'
import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import {NaiveUiResolver} from 'unplugin-vue-components/resolvers'
import {fileURLToPath, URL} from 'node:url'

const apiBase = (process.env.VITE_API_BASE || '/subtitle-finder').replace(/\/$/, '')
const backendTarget = process.env.VITE_BACKEND_TARGET || 'http://127.0.0.1:56789'

export default defineConfig ({
    plugins: [
        vue (),
        // 自动引入 naive-ui 的组件，不用手写 import
        AutoImport ({
            imports: [
                'vue',
                {
                    'naive-ui': ['useMessage', 'useDialog', 'useNotification', 'useLoadingBar']
                }
            ]
        }),
        Components ({
            resolvers: [NaiveUiResolver ()]
        })
    ],
    resolve: {
        alias: {
            '@': fileURLToPath (new URL ('./src', import.meta.url))
        }
    },
    server: {
        port: 5173,
        open: true,
        proxy: {
            [apiBase]: {
                target: backendTarget,
                changeOrigin: true
            }
        }
    }
})