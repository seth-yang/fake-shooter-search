<template>
    <n-config-provider
        :theme="isDark ? darkTheme : null"
        :theme-overrides="activeThemeOverrides"
        :locale="zhCN"
        :date-locale="dateZhCN"
    >
        <n-message-provider>
            <n-dialog-provider>
                <RouterView v-if="isLoginPage" />
                <n-layout v-else position="absolute" :class="{ 'is-dark': isDark }">
                    <n-layout-header bordered class="header">
                        <div class="brand" @click="router.push({ name: 'dashboard' })">
                            <span class="brand-mark">SF</span>
                            <span class="logo">字幕搜索工具</span>
                        </div>

                        <div class="header-right">
                            <nav v-if="user" class="nav">
                                <n-button
                                    v-for="item in navItems"
                                    :key="item.name"
                                    size="small"
                                    :type="route.name === item.name ? 'primary' : 'default'"
                                    :secondary="route.name === item.name"
                                    :quaternary="route.name !== item.name"
                                    @click="router.push({ name: item.name })"
                                >
                                    {{ item.label }}
                                </n-button>
                            </nav>

                            <div class="actions">
                                <n-switch v-model:value="isDark" size="small">
                                    <template #checked>暗色</template>
                                    <template #unchecked>亮色</template>
                                </n-switch>
                                <template v-if="user">
                                    <span class="user-chip">
                                        <span class="avatar">{{ initial }}</span>
                                        <span class="username">{{ displayName }}</span>
                                    </span>
                                    <n-button size="small" quaternary @click="signOut">退出</n-button>
                                </template>
                            </div>
                        </div>
                    </n-layout-header>

                    <n-layout-content content-style="padding: 24px;">
                        <div class="content-inner">
                            <RouterView />
                        </div>
                    </n-layout-content>
                </n-layout>
            </n-dialog-provider>
        </n-message-provider>
    </n-config-provider>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { darkTheme, zhCN, dateZhCN } from 'naive-ui'
import { logout, user } from '@/store/auth'
import { isDark } from '@/store/theme'

const route = useRoute()
const router = useRouter()

const isLoginPage = computed(() => route.name === 'login')
const displayName = computed(() => user.value?.displayName || user.value?.username || '')
const initial = computed(() => (displayName.value || 'U').slice(0, 1).toUpperCase())
const navItems = computed(() => {
    const items = [
        { name: 'dashboard', label: '首页' },
        { name: 'repositories', label: '媒体仓库' },
        { name: 'settings', label: '系统设置' }
    ]
    if (user.value?.admin) {
        items.push({ name: 'users', label: '用户管理' })
    }
    return items
})

// 主题定制：纯 JS 对象，不用 SCSS 变量
const commonThemeOverrides = {
    common: {
        primaryColor: '#2563eb',
        primaryColorHover: '#3b82f6',
        primaryColorPressed: '#1d4ed8',
        borderRadius: '8px'
    }
}

// 暗色主题使用更柔和的深灰蓝背景，并降低正文与背景的对比强度
const darkCommonOverrides = {
    ...commonThemeOverrides.common,
    bodyColor: '#202633',
    cardColor: '#282f3d',
    modalColor: '#2c3342',
    popoverColor: '#2c3342',
    tableColor: '#282f3d',
    tableColorStriped: '#2b3241',
    tableHeaderColor: '#303747',
    inputColor: '#303848',
    actionColor: '#303747',
    hoverColor: 'rgba(255, 255, 255, 0.08)',
    borderColor: '#3a4354',
    dividerColor: '#3a4354',
    textColorBase: '#dbe2ee',
    textColor1: '#dbe2ee',
    textColor2: '#b9c3d3',
    textColor3: '#98a4b6'
}

// 暗色主题下主色按钮和 secondary 主色按钮的文字需要显式提亮
const darkThemeOverrides = {
    common: darkCommonOverrides,
    Button: {
        textColorPrimary: '#ffffff',
        textColorHoverPrimary: '#ffffff',
        textColorPressedPrimary: '#ffffff',
        textColorFocusPrimary: '#ffffff',
        textColorDisabledPrimary: 'rgba(255, 255, 255, 0.65)',
        textColorTextPrimary: '#93c5fd',
        textColorTextHoverPrimary: '#bfdbfe',
        textColorTextPressedPrimary: '#60a5fa',
        textColorTextFocusPrimary: '#bfdbfe',
        textColorTextDisabledPrimary: 'rgba(147, 197, 253, 0.55)'
    }
}

const activeThemeOverrides = computed(() => isDark.value ? darkThemeOverrides : commonThemeOverrides)

async function signOut () {
    try {
        await logout()
    } finally {
        router.push({ name: 'login' })
    }
}
</script>

<style scoped>
.is-dark {
    background-color: #202633;
}

.header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16px;
    height: 64px;
    padding: 0 24px;
}

.brand {
    display: flex;
    align-items: center;
    gap: 10px;
    cursor: pointer;
    user-select: none;
}

.brand-mark {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    border-radius: 10px;
    background: linear-gradient(135deg, #1d4ed8, #60a5fa);
    color: #fff;
    font-size: 13px;
    font-weight: 700;
    letter-spacing: 0.5px;
}

.logo {
    font-size: 16px;
    font-weight: 600;
    white-space: nowrap;
}

.header-right {
    display: flex;
    align-items: center;
    gap: 16px;
    min-width: 0;
}

.nav {
    display: flex;
    align-items: center;
    gap: 4px;
}

.actions {
    display: flex;
    align-items: center;
    gap: 12px;
    padding-left: 16px;
    border-left: 1px solid rgba(148, 163, 184, 0.25);
}

.user-chip {
    display: flex;
    align-items: center;
    gap: 8px;
}

.avatar {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 28px;
    height: 28px;
    border-radius: 50%;
    background: #dbeafe;
    color: #1d4ed8;
    font-size: 12px;
    font-weight: 600;
}

.username {
    max-width: 140px;
    overflow: hidden;
    font-size: 13px;
    color: #475569;
    text-overflow: ellipsis;
    white-space: nowrap;
}

.is-dark .avatar {
    background: rgba(59, 130, 246, 0.22);
    color: #93c5fd;
}

.is-dark .username {
    color: #cbd5e1;
}

.content-inner {
    width: 100%;
    max-width: 1280px;
    margin: 0 auto;
}

@media (max-width: 860px) {
    .header {
        padding: 0 16px;
    }

    .logo,
    .username {
        display: none;
    }

    .actions {
        padding-left: 10px;
    }
}
</style>
