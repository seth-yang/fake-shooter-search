import { form, formHeaders, request } from './request'

export function login (username, password) {
    return request('/user/login', {
        method: 'POST',
        headers: formHeaders,
        body: form({ username, password })
    })
}

export function logout () {
    return request('/user/logout', { method: 'POST' })
}

export function currentUser () {
    return request('/user/current')
}
