import { beforeEach, describe, expect, it, vi } from 'vitest'

describe('useTheme', () => {
  beforeEach(() => {
    vi.resetModules()
    window.localStorage.clear()
    window.history.replaceState({}, '', '/')
    delete document.documentElement.dataset.theme
  })

  it('toggles and persists the theme', async () => {
    const { initializeTheme, toggleTheme } = await import('./useTheme')
    initializeTheme()
    expect(document.documentElement.dataset.theme).toBe('light')

    toggleTheme()
    expect(document.documentElement.dataset.theme).toBe('dark')
    expect(window.localStorage.getItem('codeleap:theme')).toBe('dark')

    toggleTheme()
    expect(document.documentElement.dataset.theme).toBe('light')
    expect(window.localStorage.getItem('codeleap:theme')).toBe('light')
  })

  it('keeps login light while restoring the saved dark theme on other routes', async () => {
    window.localStorage.setItem('codeleap:theme', 'dark')
    window.history.replaceState({}, '', '/login')
    const { initializeTheme, applyThemeForRoute } = await import('./useTheme')

    initializeTheme()
    expect(document.documentElement.dataset.theme).toBe('light')

    applyThemeForRoute('problem-list')
    expect(document.documentElement.dataset.theme).toBe('dark')

    applyThemeForRoute('login')
    expect(document.documentElement.dataset.theme).toBe('light')
  })
})
