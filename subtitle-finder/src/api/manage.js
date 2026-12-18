import { form, formHeaders, request } from './request'

const jsonHeaders = { 'Content-Type': 'application/json;charset=UTF-8' }

export function getSystemConfigs () {
    return request('/manage/configs')
}

export function updateSystemConfig (key, value) {
    return request('/manage/config/update', {
        method: 'PUT',
        headers: formHeaders,
        body: form({ key, value })
    })
}

export function getRepositories () {
    return request('/manage/repositories')
}

export function getDirectoryRoots () {
    return request('/manage/fs/roots')
}

export function listDirectories (path) {
    const query = path ? `?path=${encodeURIComponent(path)}` : ''
    return request(`/manage/fs/list${query}`)
}

export function createRepository (repository) {
    return request('/manage/repository', {
        method: 'POST',
        headers: jsonHeaders,
        body: JSON.stringify(repository)
    })
}

export function updateRepository (repository) {
    return request('/manage/repository', {
        method: 'PUT',
        headers: jsonHeaders,
        body: JSON.stringify(repository)
    })
}

export function deleteRepository (id) {
    return request(`/manage/repository/${encodeURIComponent(id)}`, { method: 'DELETE' })
}

export function listRepositoryMovies (id) {
    return request(`/manage/repository/${encodeURIComponent(id)}/movies`)
}

export function downloadSubtitle (repositoryId, moviePath) {
    return request('/manage/subtitle/download', {
        method: 'POST',
        headers: formHeaders,
        body: form({ repositoryId, moviePath })
    })
}
