<template>
    <div class="dashboard" :class="{ 'is-dark': isDark }">
        <n-card :bordered="false" class="soft-card hero-card">
            <div class="hero">
                <div>
                    <h2>欢迎回来，{{ displayName }}</h2>
                    <p>在这里管理媒体仓库、配置自动扫描任务，或为指定影片强制下载字幕。</p>
                </div>
                <n-tag :bordered="false" type="primary" round>
                    {{ user?.admin ? '管理员' : '普通用户' }}
                </n-tag>
            </div>
        </n-card>

        <div class="quick-grid">
            <n-card
                :bordered="false"
                class="soft-card quick-card"
                hoverable
                @click="router.push({ name: 'repositories' })"
            >
                <div class="quick-icon">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"
                         stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <path d="M3.5 7.5a2 2 0 0 1 2-2h3.6l2 2h7.4a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2V7.5z"/>
                    </svg>
                </div>
                <h3>媒体仓库</h3>
                <p>配置媒体目录，递归浏览影片并强制下载字幕。</p>
                <span class="quick-link">进入媒体仓库 →</span>
            </n-card>

            <n-card
                :bordered="false"
                class="soft-card quick-card"
                hoverable
                @click="router.push({ name: 'settings' })"
            >
                <div class="quick-icon">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"
                         stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <circle cx="12" cy="12" r="8.5"/>
                        <path d="M12 7.5v5l3 1.8"/>
                    </svg>
                </div>
                <h3>系统设置</h3>
                <p>配置自动扫描任务的 cron 表达式，保存后立即重新计划任务。</p>
                <span class="quick-link">进入系统设置 →</span>
            </n-card>

            <n-card
                v-if="user?.admin"
                :bordered="false"
                class="soft-card quick-card"
                hoverable
                @click="router.push({ name: 'users' })"
            >
                <div class="quick-icon">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"
                         stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <circle cx="9" cy="8.5" r="3"/>
                        <path d="M3.5 19c0-3 2.5-4.8 5.5-4.8s5.5 1.8 5.5 4.8"/>
                        <path d="M16 6.2a3 3 0 0 1 0 5.6"/>
                        <path d="M17.5 14.5c2 .5 3.5 1.9 3.5 4.5"/>
                    </svg>
                </div>
                <h3>用户管理</h3>
                <p>管理后台账号、权限与密码。</p>
                <span class="quick-link">进入用户管理 →</span>
            </n-card>
        </div>
    </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { user } from '@/store/auth'
import { isDark } from '@/store/theme'

const router = useRouter()

const displayName = computed(() => user.value?.displayName || user.value?.username || '')
</script>

<style scoped>
.dashboard {
    display: flex;
    flex-direction: column;
    gap: 16px;
}

.hero-card {
    border-radius: 16px;
    background-image: linear-gradient(120deg, rgba(37, 99, 235, 0.12), rgba(96, 165, 250, 0.05) 60%, transparent);
}

.hero {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 24px;
    padding: 6px 2px;
}

.hero h2 {
    margin: 0 0 8px;
    font-size: 22px;
    font-weight: 600;
}

.hero p {
    max-width: 640px;
    margin: 0;
    font-size: 14px;
    line-height: 1.6;
    color: #64748b;
}

.quick-grid {
    display: grid;
    gap: 16px;
    grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
}

.quick-card {
    cursor: pointer;
    transition: transform 0.18s ease, box-shadow 0.18s ease;
}

.quick-card:hover {
    transform: translateY(-2px);
    box-shadow: 0 14px 32px rgba(15, 23, 42, 0.1);
}

.quick-card :deep(.n-card__content) {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    padding: 22px;
}

.quick-icon {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 42px;
    height: 42px;
    margin-bottom: 14px;
    border-radius: 12px;
    background: rgba(37, 99, 235, 0.1);
    color: #2563eb;
}

.quick-icon svg {
    width: 22px;
    height: 22px;
}

.quick-card h3 {
    margin: 0 0 6px;
    font-size: 16px;
    font-weight: 600;
}

.quick-card p {
    margin: 0 0 18px;
    font-size: 13px;
    line-height: 1.6;
    color: #64748b;
}

.quick-link {
    margin-top: auto;
    font-size: 13px;
    font-weight: 500;
    color: #2563eb;
}

.is-dark .hero p,
.is-dark .quick-card p {
    color: #94a3b8;
}

.is-dark .quick-icon {
    background: rgba(59, 130, 246, 0.18);
    color: #93c5fd;
}

.is-dark .quick-link {
    color: #93c5fd;
}

@media (max-width: 640px) {
    .hero {
        flex-direction: column;
        align-items: flex-start;
    }
}
</style>
