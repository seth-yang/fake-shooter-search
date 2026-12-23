import {defineConfig} from 'vite'
import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import {NaiveUiResolver} from 'unplugin-vue-components/resolvers'
import {fileURLToPath, URL} from 'node:url'

const apiBase = (process.env.VITE_API_BASE || '/subtitle-finder/apis').replace(/\/$/, '')
const publicBaseRaw = (process.env.VITE_PUBLIC_BASE || '/subtitle-finder').replace(/\/$/, '')
const publicBase = publicBaseRaw ? `${publicBaseRaw}/` : '/'
const backendTarget = process.env.VITE_BACKEND_TARGET || 'http://127.0.0.1:56789'

export default defineConfig (({command}) => ({
    // 生产构建使用与后端 context-path 一致的资源前缀，开发服务器仍从根路径访问
    base: command === 'build' ? publicBase : '/',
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
}))
