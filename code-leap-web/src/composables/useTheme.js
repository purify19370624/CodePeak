import { computed, ref } from 'vue'

const STORAGE_KEY = 'codeleap:theme'

function readSavedTheme() {
  try {
    return window.localStorage.getItem(STORAGE_KEY) === 'dark' ? 'dark' : 'light'
  } catch {
    return 'light'
  }
}

const theme = ref(readSavedTheme())

function applyTheme(value) {
  const effective = value === 'dark' ? 'dark' : 'light'
  document.documentElement.dataset.theme = effective
  document.documentElement.style.colorScheme = effective
}

export function initializeTheme() {
  applyTheme(window.location.pathname === '/login' ? 'light' : theme.value)
}

export function applyThemeForRoute(routeName) {
  applyTheme(routeName === 'login' ? 'light' : theme.value)
}

export function toggleTheme() {
  theme.value = theme.value === 'dark' ? 'light' : 'dark'
  try {
    window.localStorage.setItem(STORAGE_KEY, theme.value)
  } catch {
    // 浏览器禁用本地存储时，主题仍在当前会话内生效。
  }
  const loginRoute = window.location.pathname === '/login'
  applyTheme(loginRoute ? 'light' : theme.value)
}

export function useTheme() {
  return {
    theme,
    isDark: computed(() => theme.value === 'dark'),
    toggleTheme,
  }
}
