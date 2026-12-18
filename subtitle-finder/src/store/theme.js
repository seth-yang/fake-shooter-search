import { ref, watch } from 'vue'

const STORAGE_KEY = 'subtitle-finder-theme'

export const isDark = ref(
    typeof localStorage !== 'undefined' && localStorage.getItem(STORAGE_KEY) === 'dark'
)

watch(isDark, (dark) => {
    if (typeof localStorage !== 'undefined') {
        localStorage.setItem(STORAGE_KEY, dark ? 'dark' : 'light')
    }
})
