<template>
    <n-space vertical :size="16">
        <n-card title="自动扫描任务" :bordered="false" class="soft-card">
            <n-alert type="info" :show-icon="false" style="margin-bottom: 16px">
                使用 Quartz 6/7 位 cron 表达式（秒 分 时 日 月 周 [年]）。保存后后台会立即取消原计划并按新表达式重新安排扫描任务。
            </n-alert>

            <n-form label-placement="left" label-width="112">
                <n-form-item label="cron 表达式" required>
                    <n-input
                        v-model:value="cron"
                        placeholder="例如：0 0 3 * * ?"
                        :disabled="loading || saving"
                        style="max-width: 420px"
                    />
                </n-form-item>
                <n-form-item label="常用示例">
                    <n-space>
                        <n-button
                            v-for="preset in cronPresets"
                            :key="preset.value"
                            size="small"
                            secondary
                            @click="cron = preset.value"
                        >
                            {{ preset.label }}
                        </n-button>
                    </n-space>
                </n-form-item>
                <n-form-item label="当前配置">
                    <n-text depth="3">
                        <code>{{ savedCron || '（未配置）' }}</code>
                    </n-text>
                </n-form-item>
            </n-form>

            <n-space justify="end">
                <n-button @click="load" :disabled="saving">重置</n-button>
                <n-button type="primary" :loading="saving" @click="saveCron">保存并重新计划任务</n-button>
            </n-space>
        </n-card>

        <n-card title="ASSRT 字幕源" :bordered="false" class="soft-card">
            <n-alert type="info" :show-icon="false" style="margin-bottom: 16px">
                用于 ASSRT 字幕搜索与下载认证。保存后立即生效，无需重启；此处配置优先于启动参数 <code>-Dassrt.token</code>。
            </n-alert>

            <n-form label-placement="left" label-width="112">
                <n-form-item label="API Token" required>
                    <n-input
                        v-model:value="token"
                        type="password"
                        show-password-on="click"
                        placeholder="请输入 assrt.net API Token"
                        :disabled="loading || savingToken"
                        style="max-width: 420px"
                    />
                </n-form-item>
                <n-form-item label="当前状态">
                    <n-tag :type="savedToken ? 'success' : 'warning'" size="small" :bordered="false">
                        {{ savedToken ? '已配置' : '未配置' }}
                    </n-tag>
                    <n-text v-if="savedToken" depth="3" style="margin-left: 8px; font-size: 12px">
                        {{ maskedToken }}
                    </n-text>
                </n-form-item>
            </n-form>

            <n-space justify="end">
                <n-button @click="load" :disabled="savingToken">重置</n-button>
                <n-button type="primary" :loading="savingToken" @click="saveToken">保存 Token</n-button>
            </n-space>
        </n-card>

        <n-card title="其他系统配置" :bordered="false" class="soft-card">
            <n-data-table
                :columns="configColumns"
                :data="otherConfigs"
                :loading="loading"
                striped
                :bordered="false"
                :pagination="false"
            />
        </n-card>
    </n-space>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { getSystemConfigs, updateSystemConfig } from '@/api/manage'

const CRON_KEY = 'scanner.task.cron'
const ASSRT_TOKEN_KEY = 'assrt.token'

const message = useMessage()

const configs = ref([])
const loading = ref(false)
const saving = ref(false)
const token = ref('')
const savedToken = ref('')
const savingToken = ref(false)
const cron = ref('')
const savedCron = ref('')

const cronPresets = [
    { label: '每天 03:00', value: '0 0 3 * * ?' },
    { label: '每天 07:00 和 19:00', value: '0 0 7,19 * * ?' },
    { label: '每 30 分钟', value: '0 0/30 * * * ?' },
    { label: '每 5 分钟', value: '0 0/5 * * * ?' }
]

const otherConfigs = computed(() => configs.value.filter(
    (config) => config.id !== CRON_KEY && config.id !== ASSRT_TOKEN_KEY
))

const maskedToken = computed(() => {
    const value = savedToken.value
    if (!value) {
        return ''
    }
    if (value.length <= 8) {
        return '••••••••'
    }
    return `${value.slice(0, 4)}••••••${value.slice(-4)}`
})

const configColumns = [
    { title: '配置项', key: 'id', minWidth: 200, ellipsis: { tooltip: true } },
    { title: '当前值', key: 'value', minWidth: 200, ellipsis: { tooltip: true } },
    { title: '说明', key: 'remark', minWidth: 200, ellipsis: { tooltip: true } }
]

async function load () {
    loading.value = true
    try {
        configs.value = await getSystemConfigs()
        const current = configs.value.find((config) => config.id === CRON_KEY)
        savedCron.value = current?.value || ''
        cron.value = savedCron.value
        const currentToken = configs.value.find((config) => config.id === ASSRT_TOKEN_KEY)
        savedToken.value = currentToken?.value || ''
        token.value = savedToken.value
    } catch (e) {
        message.error(e.message || '加载系统配置失败')
    } finally {
        loading.value = false
    }
}

async function saveCron () {
    const expression = cron.value.trim()
    if (!expression) {
        message.warning('请输入 cron 表达式')
        return
    }
    saving.value = true
    try {
        await updateSystemConfig(CRON_KEY, expression)
        message.success('cron 表达式已保存，自动扫描任务已重新计划')
        await load()
    } catch (e) {
        message.error(e.message || '保存 cron 表达式失败')
    } finally {
        saving.value = false
    }
}

async function saveToken () {
    const value = token.value.trim()
    if (!value) {
        message.warning('请输入 ASSRT API Token')
        return
    }
    savingToken.value = true
    try {
        await updateSystemConfig(ASSRT_TOKEN_KEY, value)
        message.success('ASSRT Token 已保存，立即生效')
        await load()
    } catch (e) {
        message.error(e.message || '保存 ASSRT Token 失败')
    } finally {
        savingToken.value = false
    }
}

onMounted(load)
</script>
