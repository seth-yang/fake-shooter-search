import { form, formHeaders, request } from './request'

export function listUsers () {
    return request('/user/list')
}

export function createUser ({ username, password, displayName, admin, enabled }) {
    return request('/user/create', {
        method: 'POST',
        headers: formHeaders,
        body: form({
            username,
            password,
            displayName,
            admin: String(admin),
            enabled: String(enabled)
        })
    })
}

export function updateUser (id, { displayName, admin, enabled }) {
    return request(`/user/update/${encodeURIComponent(id)}`, {
        method: 'PUT',
        headers: formHeaders,
        body: form({
            displayName,
            admin: String(admin),
            enabled: String(enabled)
        })
    })
}

export function deleteUser (id) {
    return request(`/user/delete/${encodeURIComponent(id)}`, { method: 'DELETE' })
}

export function changePassword ({ currentPassword, newPassword }) {
    return request('/user/password', {
        method: 'POST',
        headers: formHeaders,
        body: form({ currentPassword, newPassword })
    })
}
