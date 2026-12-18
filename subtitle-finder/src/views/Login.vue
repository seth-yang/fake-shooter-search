<template>
    <div class="login-shell" :class="{ 'is-dark': isDark }">
        <div class="login-theme">
            <n-switch v-model:value="isDark" size="small">
                <template #checked>暗色</template>
                <template #unchecked>亮色</template>
            </n-switch>
        </div>

        <div class="login-wrapper">
            <div class="brand">
                <div class="brand-mark">SF</div>
                <h1>字幕搜索工具</h1>
                <p>Subtitle Finder · 管理你的影片字幕库</p>
            </div>

            <n-card class="login-card" :bordered="false">
                <div class="card-header">
                    <h2>登录</h2>
                    <p>使用分配给你的账号继续</p>
                </div>

                <n-form size="large" @submit.prevent="submit">
                    <n-form-item label="用户名" required>
                        <n-input
                            v-model:value="username"
                            placeholder="请输入用户名"
                            :disabled="loading"
                            autocomplete="username"
                        />
                    </n-form-item>
                    <n-form-item label="密码" required>
                        <n-input
                            v-model:value="password"
                            type="password"
                            show-password-on="click"
                            placeholder="请输入密码"
                            :disabled="loading"
                            autocomplete="current-password"
                            @keyup.enter="submit"
                        />
                    </n-form-item>

                    <n-alert v-if="error" class="login-error" type="error" :show-icon="false">
                        {{ error }}
                    </n-alert>

                    <n-button
                        class="submit-button"
                        type="primary"
                        attr-type="submit"
                        size="large"
                        block
                        :loading="loading"
                        :disabled="!username || !password"
                    >
                        登 录
                    </n-button>
                </n-form>

                <div class="card-footer">账号由管理员在用户管理中创建</div>
            </n-card>
        </div>
    </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { login } from '@/store/auth'
import { isDark } from '@/store/theme'

const route = useRoute()
const router = useRouter()

const username = ref('')
const password = ref('')
const loading = ref(false)
const error = ref('')

async function submit () {
    if (!username.value || !password.value) {
        return
    }
    loading.value = true
    error.value = ''
    try {
        await login(username.value.trim(), password.value)
        const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
        router.push(redirect)
    } catch (e) {
        error.value = e.message || '登录失败，请稍后重试'
    } finally {
        loading.value = false
    }
}
</script>

<style scoped>
.login-shell {
    position: relative;
    display: flex;
    align-items: center;
    justify-content: center;
    min-height: 100vh;
    padding: 32px 16px;
    overflow: hidden;
    background:
        radial-gradient(900px 480px at 50% -10%, rgba(37, 99, 235, 0.14), transparent 65%),
        radial-gradient(700px 420px at 100% 100%, rgba(96, 165, 250, 0.14), transparent 65%),
        #f4f7fc;
}

.login-shell.is-dark {
    background:
        radial-gradient(900px 480px at 50% -10%, rgba(59, 130, 246, 0.2), transparent 65%),
        radial-gradient(700px 420px at 100% 100%, rgba(37, 99, 235, 0.16), transparent 65%),
        #0f1115;
}

.login-theme {
    position: absolute;
    top: 24px;
    right: 24px;
    z-index: 2;
}

.login-wrapper {
    position: relative;
    z-index: 1;
    width: 100%;
    max-width: 400px;
}

.brand {
    margin-bottom: 24px;
    text-align: center;
}

.brand-mark {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 52px;
    height: 52px;
    margin: 0 auto 14px;
    border-radius: 14px;
    background: linear-gradient(135deg, #1d4ed8, #60a5fa);
    color: #fff;
    font-size: 19px;
    font-weight: 700;
    letter-spacing: 1px;
    box-shadow: 0 10px 24px rgba(37, 99, 235, 0.3);
}

.brand h1 {
    margin: 0 0 6px;
    font-size: 24px;
    font-weight: 600;
    color: #0f172a;
}

.brand p {
    margin: 0;
    font-size: 13px;
    color: #64748b;
}

.is-dark .brand h1 {
    color: #f1f5f9;
}

.is-dark .brand p {
    color: #94a3b8;
}

.login-card {
    border-radius: 16px;
    box-shadow: 0 18px 48px rgba(15, 23, 42, 0.1);
}

.is-dark .login-card {
    border: 1px solid rgba(255, 255, 255, 0.07);
    box-shadow: 0 18px 48px rgba(0, 0, 0, 0.45);
}

.login-card :deep(.n-card__content) {
    padding: 32px;
}

.card-header {
    margin-bottom: 24px;
}

.card-header h2 {
    margin: 0 0 6px;
    font-size: 21px;
    font-weight: 600;
}

.card-header p {
    margin: 0;
    font-size: 13px;
    color: #64748b;
}

.is-dark .card-header p {
    color: #94a3b8;
}

.login-card :deep(.n-form-item-label__text) {
    font-weight: 600;
}

.login-error {
    margin-bottom: 18px;
}

.submit-button {
    margin-top: 4px;
}

.card-footer {
    margin-top: 22px;
    text-align: center;
    font-size: 12px;
    color: #94a3b8;
}
</style>
