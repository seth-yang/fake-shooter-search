import { ref } from 'vue'
import { currentUser, login as loginRequest, logout as logoutRequest } from '@/api/auth'

export const user = ref(null)
export const ready = ref(false)

let pending = null

export function ensureLoaded () {
    if (ready.value) {
        return Promise.resolve(user.value)
    }
    if (pending) {
        return pending
    }
    pending = currentUser()
        .then((current) => {
            user.value = current
            return current
        })
        .catch(() => {
            user.value = null
            return null
        })
        .finally(() => {
            ready.value = true
            pending = null
        })
    return pending
}

export async function login (username, password) {
    const current = await loginRequest(username, password)
    user.value = current
    ready.value = true
    return current
}

export async function logout () {
    try {
        await logoutRequest()
    } finally {
        user.value = null
        ready.value = true
    }
}
