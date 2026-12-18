<template>
    <n-space vertical :size="16">
        <n-card title="媒体仓库" :bordered="false" class="soft-card">
            <template #header-extra>
                <n-button type="primary" @click="openCreate">新建仓库</n-button>
            </template>
            <n-data-table
                :columns="repositoryColumns"
                :data="repositories"
                :loading="loadingRepositories"
                striped
                :bordered="false"
                :pagination="false"
            />
        </n-card>

        <n-card
            :title="activeRepoTitle"
            :bordered="false"
            class="soft-card"
        >
            <template #header-extra>
                <n-space v-if="activeRepository" align="center">
                    <n-text depth="3">共 {{ filteredMovies.length }} 个视频</n-text>
                    <n-input
                        v-model:value="keyword"
                        placeholder="按文件名或路径过滤"
                        clearable
                        style="width: 220px"
                    />
                    <n-button :loading="loadingMovies" @click="refreshMovies">刷新</n-button>
                </n-space>
            </template>

            <n-empty v-if="!activeRepository" description="请先在上方选择一个媒体仓库" />
            <n-data-table
                v-else
                :columns="movieColumns"
                :data="filteredMovies"
                :loading="loadingMovies"
                striped
                :bordered="false"
                :pagination="{ pageSize: 10 }"
            />
        </n-card>
    </n-space>

    <n-modal
        v-model:show="repoFormVisible"
        preset="card"
        :title="editingRepoId ? '编辑媒体仓库' : '新建媒体仓库'"
        style="width: 540px; max-width: calc(100vw - 32px)"
    >
        <n-form label-placement="left" label-width="72">
            <n-form-item label="名称" required>
                <n-input v-model:value="repoForm.name" placeholder="例如：电影仓库" />
            </n-form-item>
            <n-form-item label="类型" required>
                <n-radio-group v-model:value="repoForm.type">
                    <n-space :size="20">
                        <n-radio value="Movie">电影</n-radio>
                        <n-radio value="TV">剧集</n-radio>
                    </n-space>
                </n-radio-group>
            </n-form-item>
            <n-form-item label="目录" required>
                <div class="location-row">
                    <n-input
                        v-model:value="repoForm.location"
                        placeholder="服务端磁盘绝对路径，例如 D:\media\movies"
                    />
                    <n-button @click="openDirectoryPicker">浏览...</n-button>
                </div>
            </n-form-item>
        </n-form>
        <n-text depth="3" style="font-size: 12px">
            目录路径需为后端服务所在机器上的可访问路径，扫描时会递归查找所有视频文件。
            可点击“浏览...”选择目录；Docker 部署时只能选择已挂载进容器的目录。
            剧集仓库下载压缩包时，若包含多集字幕会全部展开保留。
        </n-text>

        <template #footer>
            <n-space justify="end">
                <n-button @click="repoFormVisible = false">取消</n-button>
                <n-button type="primary" :loading="savingRepo" @click="saveRepo">保存</n-button>
            </n-space>
        </template>
    </n-modal>

    <n-modal
        v-model:show="dirPickerVisible"
        preset="card"
        title="选择媒体目录"
        style="width: 640px; max-width: calc(100vw - 32px)"
    >
        <n-form label-placement="left" label-width="68" style="margin-bottom: 4px">
            <n-form-item label="根目录">
                <n-select
                    v-model:value="dirRootPath"
                    :options="dirRootOptions"
                    size="small"
                    :disabled="dirLoading || !dirRootOptions.length"
                    style="max-width: 360px"
                    @update:value="changeRoot"
                />
            </n-form-item>
        </n-form>

        <div class="dir-toolbar">
            <n-button size="small" :disabled="!dirParent || dirLoading" @click="goParent">上一级</n-button>
            <n-input
                :value="dirCurrent"
                size="small"
                readonly
                placeholder="当前目录"
                class="dir-path"
            />
            <n-button size="small" :loading="dirLoading" @click="refreshDirectory">刷新</n-button>
        </div>

        <n-alert v-if="dirError" type="error" :show-icon="false" style="margin-top: 12px">
            {{ dirError }}
        </n-alert>

        <div class="dir-list">
            <n-spin :show="dirLoading">
                <n-empty
                    v-if="!dirLoading && !dirError && !dirEntries.length"
                    description="没有子目录"
                    style="padding: 40px 0"
                />
                <div
                    v-for="entry in dirEntries"
                    :key="entry.path"
                    class="dir-row"
                    @click="enterDirectory(entry)"
                >
                    <span class="dir-name">{{ entry.name }}</span>
                    <span class="dir-enter">进入</span>
                </div>
            </n-spin>
        </div>

        <n-alert v-if="dirCurrent && !dirWritable" type="warning" :show-icon="false" style="margin-top: 12px">
            当前目录不可写，扫描可以正常使用，但下载字幕时可能无法保存文件。
        </n-alert>

        <n-text depth="3" style="display: block; margin-top: 12px; font-size: 12px">
            浏览的是后端服务所在机器的目录；Docker 部署时只能看到已挂载进容器的目录。
        </n-text>

        <template #footer>
            <n-space justify="end">
                <n-button @click="dirPickerVisible = false">取消</n-button>
                <n-button
                    type="primary"
                    :disabled="!dirCurrent || dirLoading"
                    @click="chooseCurrentDirectory"
                >
                    选择当前目录
                </n-button>
            </n-space>
        </template>
    </n-modal>
</template>

<script setup>
import { computed, h, onMounted, ref } from 'vue'
import { NButton, NPopconfirm, NSpace, NTag } from 'naive-ui'
import {
    createRepository,
    deleteRepository,
    downloadSubtitle,
    getDirectoryRoots,
    getRepositories,
    listDirectories,
    listRepositoryMovies,
    updateRepository
} from '@/api/manage'

const message = useMessage()

const repositories = ref([])
const loadingRepositories = ref(false)
const activeRepository = ref(null)
const movies = ref([])
const loadingMovies = ref(false)
const keyword = ref('')
const downloadingPath = ref(null)

const repoFormVisible = ref(false)
const editingRepoId = ref(null)
const repoForm = ref({ name: '', location: '', type: 'Movie' })
const savingRepo = ref(false)

const dirPickerVisible = ref(false)
const dirRoots = ref([])
const dirRootPath = ref(null)
const dirCurrent = ref('')
const dirParent = ref(null)
const dirWritable = ref(true)
const dirEntries = ref([])
const dirLoading = ref(false)
const dirError = ref('')

const dirRootOptions = computed(() =>
    dirRoots.value.map((root) => ({ label: root.name || root.path, value: root.path }))
)

const activeRepoTitle = computed(() => {
    if (!activeRepository.value) {
        return '媒体文件'
    }
    const typeLabel = activeRepository.value.type === 'TV' ? '剧集' : '电影'
    return `媒体文件 - ${activeRepository.value.name}（${typeLabel}）`
})

const filteredMovies = computed(() => {
    const kw = keyword.value.trim().toLowerCase()
    if (!kw) {
        return movies.value
    }
    return movies.value.filter((movie) =>
        movie.name.toLowerCase().includes(kw) || movie.path.toLowerCase().includes(kw))
})

const repositoryColumns = computed(() => [
    {
        title: '名称',
        key: 'name',
        minWidth: 180,
        render: (row) => h('div', { style: 'display: flex; align-items: center; gap: 8px' }, [
            h('span', row.name),
            activeRepository.value?.id === row.id
                ? h(NTag, { type: 'primary', size: 'small', bordered: false }, { default: () => '当前' })
                : null
        ])
    },
    {
        title: '类型',
        key: 'type',
        width: 90,
        render: (row) => h(NTag, {
            type: row.type === 'TV' ? 'warning' : 'info',
            size: 'small',
            bordered: false
        }, { default: () => row.type === 'TV' ? '剧集' : '电影' })
    },
    { title: '目录', key: 'location', ellipsis: { tooltip: true } },
    {
        title: '操作',
        key: 'actions',
        width: 250,
        render: (row) => h(NSpace, { size: 'small' }, {
            default: () => [
                h(NButton, {
                    size: 'small',
                    type: 'primary',
                    secondary: true,
                    onClick: () => selectRepository(row)
                }, { default: () => '查看媒体' }),
                h(NButton, { size: 'small', onClick: () => openEdit(row) }, { default: () => '编辑' }),
                h(NPopconfirm, { onPositiveClick: () => removeRepository(row) }, {
                    trigger: () => h(NButton, { size: 'small', type: 'error', tertiary: true },
                        { default: () => '删除' }),
                    default: () => '确定删除该仓库？不会删除磁盘上的文件。'
                })
            ]
        })
    }
])

const movieColumns = computed(() => [
    { title: '文件', key: 'name', minWidth: 220, ellipsis: { tooltip: true } },
    { title: '相对路径', key: 'path', minWidth: 260, ellipsis: { tooltip: true } },
    { title: '大小', key: 'size', width: 110, render: (row) => formatSize(row.size) },
    {
        title: '字幕',
        key: 'hasSubtitle',
        width: 110,
        render: (row) => h(NTag, {
            type: row.hasSubtitle ? 'success' : 'warning',
            bordered: false
        }, { default: () => row.hasSubtitle ? '已有字幕' : '无字幕' })
    },
    {
        title: '操作',
        key: 'actions',
        width: 140,
        render: (row) => h(NPopconfirm, { onPositiveClick: () => downloadMovie(row) }, {
            trigger: () => h(NButton, {
                size: 'small',
                type: 'primary',
                loading: downloadingPath.value === row.path,
                disabled: !!downloadingPath.value && downloadingPath.value !== row.path
            }, { default: () => '强制下载' }),
            default: () => {
                if (activeRepository.value?.type === 'TV') {
                    return '确定搜索并下载该剧集的字幕？若压缩包包含多集字幕将全部展开保留。'
                }
                return row.hasSubtitle
                    ? '该影片已有字幕，强制下载会重新搜索并覆盖，确定继续？'
                    : '确定搜索并下载该影片的字幕？'
            }
        })
    }
])

function formatSize (bytes) {
    if (bytes == null) {
        return '—'
    }
    const units = ['B', 'KB', 'MB', 'GB', 'TB']
    let value = bytes
    let index = 0
    while (value >= 1024 && index < units.length - 1) {
        value /= 1024
        index++
    }
    return `${value.toFixed(index === 0 ? 0 : 1)} ${units[index]}`
}

async function loadRepositories () {
    loadingRepositories.value = true
    try {
        repositories.value = await getRepositories()
        if (activeRepository.value) {
            const current = repositories.value.find((repo) => repo.id === activeRepository.value.id)
            activeRepository.value = current || null
            if (!current) {
                movies.value = []
            }
        }
    } catch (e) {
        message.error(e.message || '加载仓库列表失败')
    } finally {
        loadingRepositories.value = false
    }
}

async function loadMovies (repositoryId) {
    loadingMovies.value = true
    try {
        movies.value = await listRepositoryMovies(repositoryId)
    } catch (e) {
        movies.value = []
        message.error(e.message || '扫描仓库目录失败')
    } finally {
        loadingMovies.value = false
    }
}

async function selectRepository (row) {
    activeRepository.value = row
    keyword.value = ''
    await loadMovies(row.id)
}

async function refreshMovies () {
    if (activeRepository.value) {
        await loadMovies(activeRepository.value.id)
    }
}

function openCreate () {
    editingRepoId.value = null
    repoForm.value = { name: '', location: '', type: 'Movie' }
    repoFormVisible.value = true
}

function openEdit (row) {
    editingRepoId.value = row.id
    repoForm.value = { name: row.name, location: row.location || '', type: row.type || 'Movie' }
    repoFormVisible.value = true
}

async function saveRepo () {
    const current = repoForm.value
    if (!current.name.trim()) {
        message.warning('请输入仓库名称')
        return
    }
    if (!current.location.trim()) {
        message.warning('请输入仓库目录')
        return
    }

    savingRepo.value = true
    try {
        if (editingRepoId.value) {
            await updateRepository({
                id: editingRepoId.value,
                name: current.name.trim(),
                location: current.location.trim(),
                type: current.type || 'Movie'
            })
            message.success('仓库已更新')
            repoFormVisible.value = false
            await loadRepositories()
            if (activeRepository.value?.id === editingRepoId.value) {
                await loadMovies(editingRepoId.value)
            }
        } else {
            const created = await createRepository({
                name: current.name.trim(),
                location: current.location.trim(),
                type: current.type || 'Movie'
            })
            message.success('仓库已创建')
            repoFormVisible.value = false
            await loadRepositories()
            const target = repositories.value.find((repo) => repo.id === created?.id)
            if (target) {
                await selectRepository(target)
            }
        }
    } catch (e) {
        message.error(e.message || '保存仓库失败')
    } finally {
        savingRepo.value = false
    }
}

async function removeRepository (row) {
    try {
        await deleteRepository(row.id)
        message.success('仓库已删除')
        if (activeRepository.value?.id === row.id) {
            activeRepository.value = null
            movies.value = []
        }
        await loadRepositories()
    } catch (e) {
        message.error(e.message || '删除仓库失败')
    }
}

async function downloadMovie (row) {
    if (!activeRepository.value) {
        return
    }
    const repositoryId = activeRepository.value.id
    downloadingPath.value = row.path
    try {
        const saved = await downloadSubtitle(repositoryId, row.path)
        const paths = Array.isArray(saved) ? saved : (saved ? [saved] : [])
        if (paths.length > 1) {
            message.success(`已展开并保存 ${paths.length} 个字幕文件`, { duration: 5000 })
        } else {
            message.success(`字幕已下载：${paths[0] || ''}`, { duration: 5000 })
        }
        await loadMovies(repositoryId)
    } catch (e) {
        message.error(e.message || '下载字幕失败', { duration: 5000 })
    } finally {
        downloadingPath.value = null
    }
}

async function loadDirectory (path) {
    if (!path) {
        return false
    }
    dirLoading.value = true
    dirError.value = ''
    try {
        const listing = await listDirectories(path)
        dirCurrent.value = listing?.path || path
        dirParent.value = listing?.parent || null
        dirWritable.value = listing?.writable !== false
        dirEntries.value = Array.isArray(listing?.directories) ? listing.directories : []
        syncRootSelection()
        return true
    } catch (e) {
        dirError.value = e.message || '读取目录失败'
        return false
    } finally {
        dirLoading.value = false
    }
}

function syncRootSelection () {
    if (!dirCurrent.value || !dirRoots.value.length) {
        return
    }
    const current = dirCurrent.value.toLowerCase()
    const matches = dirRoots.value.filter((root) => {
        const rootPath = (root.path || '').toLowerCase()
        if (!rootPath) {
            return false
        }
        if (current === rootPath) {
            return true
        }
        if (rootPath.endsWith('\\') || rootPath.endsWith('/')) {
            return current.startsWith(rootPath)
        }
        return current.startsWith(rootPath + '\\') || current.startsWith(rootPath + '/')
    })
    if (matches.length) {
        matches.sort((a, b) => (b.path || '').length - (a.path || '').length)
        dirRootPath.value = matches[0].path
    }
}

async function openDirectoryPicker () {
    dirPickerVisible.value = true
    dirError.value = ''
    dirRoots.value = []
    dirRootPath.value = null
    dirCurrent.value = ''
    dirParent.value = null
    dirWritable.value = true
    dirEntries.value = []
    dirLoading.value = true
    try {
        dirRoots.value = await getDirectoryRoots() || []
        if (!dirRoots.value.length) {
            dirError.value = '服务端没有可浏览的根目录，请检查 media.roots 配置'
            return
        }
        dirRootPath.value = dirRoots.value[0].path
        const location = repoForm.value.location.trim()
        let loaded = false
        if (location) {
            loaded = await loadDirectory(location)
        }
        if (!loaded) {
            await loadDirectory(dirRoots.value[0].path)
        }
    } catch (e) {
        dirError.value = e.message || '加载根目录失败'
    } finally {
        dirLoading.value = false
    }
}

async function changeRoot (value) {
    if (value) {
        await loadDirectory(value)
    }
}

async function goParent () {
    if (dirParent.value) {
        await loadDirectory(dirParent.value)
    }
}

async function refreshDirectory () {
    if (dirCurrent.value) {
        await loadDirectory(dirCurrent.value)
    }
}

async function enterDirectory (entry) {
    if (entry?.path) {
        await loadDirectory(entry.path)
    }
}

function chooseCurrentDirectory () {
    if (!dirCurrent.value) {
        return
    }
    repoForm.value.location = dirCurrent.value
    dirPickerVisible.value = false
}

onMounted(async () => {
    await loadRepositories()
    if (!activeRepository.value && repositories.value.length > 0) {
        await selectRepository(repositories.value[0])
    }
})
</script>

<style scoped>
.location-row {
    display: flex;
    align-items: center;
    gap: 8px;
    width: 100%;
}

.location-row .n-input {
    flex: 1;
    min-width: 0;
}

.dir-toolbar {
    display: flex;
    align-items: center;
    gap: 8px;
}

.dir-path {
    flex: 1;
    min-width: 0;
}

.dir-list {
    min-height: 240px;
    max-height: 340px;
    margin-top: 12px;
    padding: 6px;
    overflow-y: auto;
    border: 1px solid rgba(148, 163, 184, 0.3);
    border-radius: 8px;
}

.dir-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 8px 10px;
    border-radius: 6px;
    cursor: pointer;
    transition: background-color 0.15s ease;
}

.dir-row:hover {
    background-color: rgba(37, 99, 235, 0.08);
}

.dir-name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}

.dir-enter {
    flex-shrink: 0;
    font-size: 12px;
    color: #2563eb;
}
</style>
