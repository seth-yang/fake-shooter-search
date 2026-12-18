import { createRouter, createWebHistory } from 'vue-router'
import { ensureLoaded, user } from '@/store/auth'

const router = createRouter({
    history: createWebHistory(import.meta.env.BASE_URL),
    routes: [
        {
            path: '/',
            name: 'dashboard',
            component: () => import('@/views/Dashboard.vue'),
            meta: { title: 'Dashboard' }
        },
        {
            path: '/repositories',
            name: 'repositories',
            component: () => import('@/views/Repositories.vue'),
            meta: { title: '媒体仓库' }
        },
        {
            path: '/settings',
            name: 'settings',
            component: () => import('@/views/Settings.vue'),
            meta: { title: '系统设置' }
        },
        {
            path: '/users',
            name: 'users',
            component: () => import('@/views/Users.vue'),
            meta: { title: '用户管理' }
        },
        {
            path: '/login',
            name: 'login',
            component: () => import('@/views/Login.vue'),
            meta: { title: '登录', public: true }
        },
        {
            path: '/:pathMatch(.*)*',
            redirect: '/'
        }
    ]
})

router.beforeEach(async (to) => {
    await ensureLoaded()

    if (to.meta.public) {
        if (to.name === 'login' && user.value) {
            return { name: 'dashboard' }
        }
        return true
    }

    if (!user.value) {
        return { name: 'login', query: { redirect: to.fullPath } }
    }
    return true
})

export default router
