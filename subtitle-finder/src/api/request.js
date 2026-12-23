const API_BASE = (import.meta.env.VITE_API_BASE || '/subtitle-finder/apis').replace(/\/$/, '')

export const formHeaders = { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' }

export function form (values) {
    return new URLSearchParams(values).toString()
}

export async function request (path, options = {}) {
    let response
    try {
        response = await fetch(API_BASE + path, {
            credentials: 'include',
            ...options
        })
    } catch (e) {
        throw new Error('无法连接到服务器，请稍后重试')
    }

    let payload
    try {
        payload = await response.json()
    } catch (e) {
        throw new Error(`请求失败（HTTP ${response.status}）`)
    }

    if (!payload || payload.code !== 0) {
        const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
        error.status = response.status
        error.code = payload?.code
        throw error
    }

    return payload.result
}
