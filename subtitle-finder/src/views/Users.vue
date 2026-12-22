<template>
    <n-card title="用户管理" :bordered="false" class="soft-card">
        <template #header-extra>
            <n-space>
                <n-button @click="openPasswordDialog">修改密码</n-button>
                <n-button type="primary" @click="openCreate">新建用户</n-button>
            </n-space>
        </template>

        <n-data-table
            :columns="columns"
            :data="users"
            :loading="loading"
            :pagination="{ pageSize: 10 }"
            striped
            :bordered="false"
        />
    </n-card>

    <n-modal
        v-model:show="formVisible"
        preset="card"
        :title="editingId ? '编辑用户' : '新建用户'"
        style="width: 460px; max-width: calc(100vw - 32px)"
    >
        <n-form label-placement="left" label-width="78">
            <n-form-item label="用户名" required>
                <n-input
                    v-model:value="form.username"
                    placeholder="3-64 位，不含空格"
                    :disabled="!!editingId"
                />
            </n-form-item>
            <n-form-item v-if="!editingId" label="密码" required>
                <n-input
                    v-model:value="form.password"
                    type="password"
                    show-password-on="click"
                    placeholder="至少 6 位"
                />
            </n-form-item>
            <n-form-item label="显示名称">
                <n-input v-model:value="form.displayName" placeholder="可选" />
            </n-form-item>
            <n-form-item label="管理员">
                <n-switch v-model:value="form.admin" />
            </n-form-item>
            <n-form-item label="启用">
                <n-switch v-model:value="form.enabled" />
            </n-form-item>
        </n-form>

        <template #footer>
            <n-space justify="end">
                <n-button @click="formVisible = false">取消</n-button>
                <n-button type="primary" :loading="saving" @click="save">保存</n-button>
            </n-space>
        </template>
    </n-modal>

    <n-modal
        v-model:show="passwordVisible"
        preset="card"
        title="修改密码"
        style="width: 420px; max-width: calc(100vw - 32px)"
    >
        <n-form label-placement="left" label-width="120">
            <n-form-item label="当前密码" required label-style="white-space: nowrap">
                <n-input
                    v-model:value="passwordForm.currentPassword"
                    type="password"
                    show-password-on="click"
                    placeholder="请输入当前密码"
                />
            </n-form-item>
            <n-form-item label="新密码" required label-style="white-space: nowrap">
                <n-input
                    v-model:value="passwordForm.newPassword"
                    type="password"
                    show-password-on="click"
                    placeholder="至少 6 位"
                />
            </n-form-item>
            <n-form-item label="确认新密码" required label-style="white-space: nowrap">
                <n-input
                    v-model:value="passwordForm.confirmPassword"
                    type="password"
                    show-password-on="click"
                    placeholder="请再次输入新密码"
                />
            </n-form-item>
        </n-form>

        <template #footer>
            <n-space justify="end">
                <n-button @click="passwordVisible = false">取消</n-button>
                <n-button type="primary" :loading="changingPassword" @click="savePassword">确定</n-button>
            </n-space>
        </template>
    </n-modal>
</template>

<script setup>
import { h, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { NButton, NPopconfirm, NSpace, NTag } from 'naive-ui'
import { logout, user } from '@/store/auth'
import {
    changePassword as changePasswordRequest,
    createUser as createUserRequest,
    deleteUser as deleteUserRequest,
    listUsers,
    updateUser as updateUserRequest
} from '@/api/user'

const message = useMessage()
const router = useRouter()

const users = ref([])
const loading = ref(false)
const saving = ref(false)
const changingPassword = ref(false)

const formVisible = ref(false)
const editingId = ref(null)
const form = ref(emptyForm())

const passwordVisible = ref(false)
const passwordForm = ref(emptyPasswordForm())

const columns = [
    { title: '用户名', key: 'username' },
    { title: '显示名称', key: 'displayName', render: (row) => row.displayName || '—' },
    {
        title: '角色',
        key: 'admin',
        render: (row) => h(NTag, { type: row.admin ? 'primary' : 'default', bordered: false },
            { default: () => row.admin ? '管理员' : '普通用户' })
    },
    {
        title: '状态',
        key: 'enabled',
        render: (row) => h(NTag, { type: row.enabled ? 'success' : 'error', bordered: false },
            { default: () => row.enabled ? '启用' : '停用' })
    },
    { title: '创建时间', key: 'createdAt' },
    { title: '最后登录', key: 'lastLoginAt', render: (row) => row.lastLoginAt || '—' },
    {
        title: '操作',
        key: 'actions',
        render: (row) => h(NSpace, null, {
            default: () => [
                h(NButton, { size: 'small', onClick: () => openEdit(row) }, { default: () => '编辑' }),
                h(NPopconfirm, { onPositiveClick: () => remove(row) }, {
                    trigger: () => h(NButton, {
                        size: 'small',
                        type: 'error',
                        tertiary: true,
                        disabled: row.id === user.value?.id
                    }, { default: () => '删除' }),
                    default: () => '确定删除该用户？'
                })
            ]
        })
    }
]

function emptyForm () {
    return { username: '', password: '', displayName: '', admin: false, enabled: true }
}

function emptyPasswordForm () {
    return { currentPassword: '', newPassword: '', confirmPassword: '' }
}

async function load () {
    loading.value = true
    try {
        users.value = await listUsers()
    } catch (e) {
        message.error(e.message || '加载用户列表失败')
    } finally {
        loading.value = false
    }
}

function openCreate () {
    editingId.value = null
    form.value = emptyForm()
    formVisible.value = true
}

function openEdit (row) {
    editingId.value = row.id
    form.value = {
        username: row.username,
        password: '',
        displayName: row.displayName || '',
        admin: !!row.admin,
        enabled: !!row.enabled
    }
    formVisible.value = true
}

async function save () {
    const current = form.value
    if (!editingId.value && (!current.username.trim() || current.password.length < 6)) {
        message.warning('请填写用户名和至少 6 位的密码')
        return
    }
    saving.value = true
    try {
        if (editingId.value) {
            await updateUserRequest(editingId.value, current)
        } else {
            await createUserRequest(current)
        }
        message.success('保存成功')
        formVisible.value = false
        await load()
    } catch (e) {
        message.error(e.message || '保存失败')
    } finally {
        saving.value = false
    }
}

async function remove (row) {
    try {
        await deleteUserRequest(row.id)
        message.success('用户已删除')
        await load()
    } catch (e) {
        message.error(e.message || '删除失败')
    }
}

function openPasswordDialog () {
    passwordForm.value = emptyPasswordForm()
    passwordVisible.value = true
}

async function savePassword () {
    const current = passwordForm.value
    if (!current.currentPassword || current.newPassword.length < 6) {
        message.warning('请填写当前密码和至少 6 位的新密码')
        return
    }
    if (current.newPassword !== current.confirmPassword) {
        message.warning('两次输入的新密码不一致')
        return
    }
    changingPassword.value = true
    try {
        await changePasswordRequest(current)
        await logout()
        message.success('密码已修改，请使用新密码重新登录')
        passwordVisible.value = false
        router.push({ name: 'login' })
    } catch (e) {
        message.error(e.message || '修改密码失败')
    } finally {
        changingPassword.value = false
    }
}

onMounted(load)
</script>
