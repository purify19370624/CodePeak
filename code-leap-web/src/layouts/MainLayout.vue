<template>
  <div class="app-shell">
    <header v-if="!isCatalog" class="topbar" :class="{ 'workspace-topbar': isWorkspace }">
      <div class="topbar-inner">
        <router-link class="brand" :to="homeTarget" aria-label="CodeLeap 首页">
          <span class="brand-mark" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none">
              <path d="M8.4 7 3.8 12l4.6 5M15.6 7l4.6 5-4.6 5M13.7 5.5l-3.4 13" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </span>
          <span class="brand-copy">
            <strong>CodeLeap</strong>
          </span>
        </router-link>

        <nav v-if="isAdminWorkspace" class="desktop-nav" aria-label="管理后台导航">
          <router-link
            v-for="item in primaryNav"
            :key="item.key"
            :to="item.to"
            class="nav-link"
            :class="{ active: isActive(item.key) }"
          >
            {{ item.label }}
          </router-link>
        </nav>

        <div class="topbar-actions">
          <router-link
            v-if="store.isAdmin"
            class="workspace-switch"
            :to="isAdminWorkspace ? '/' : '/admin'"
          >
            {{ isAdminWorkspace ? '用户端' : '管理后台' }}
          </router-link>

          <el-dropdown trigger="click" @command="onCommand">
            <button class="user-trigger" type="button" aria-label="打开用户菜单">
              <el-avatar :size="30" :src="store.user?.avatar">
                {{ userInitial }}
              </el-avatar>
              <span class="user-name">{{ displayName }}</span>
              <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                <path d="m6 8 4 4 4-4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
              </svg>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item v-if="store.isAdmin && !isAdminWorkspace" command="admin">管理后台</el-dropdown-item>
                <el-dropdown-item v-if="store.isAdmin && isAdminWorkspace" command="user-home">进入用户端</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>

          <button class="menu-trigger" type="button" aria-label="打开导航菜单" @click="mobileOpen = true">
            <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M5 7h14M5 12h14M5 17h14" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" />
            </svg>
          </button>
        </div>
      </div>
    </header>

    <main class="app-main" :class="{ 'workspace-main': isWorkspace }">
      <router-view v-if="isWorkspace || isCatalog || isProfile" />
      <div v-else class="standard-content">
        <router-view />
      </div>
    </main>

    <el-drawer v-if="!isCatalog" v-model="mobileOpen" direction="rtl" size="min(86vw, 330px)" :with-header="false">
      <div class="mobile-panel">
        <div class="mobile-profile">
          <el-avatar :size="42" :src="store.user?.avatar">{{ userInitial }}</el-avatar>
          <div>
            <strong>{{ displayName }}</strong>
            <span>{{ store.user?.email || store.user?.username }}</span>
          </div>
        </div>
        <nav class="mobile-nav" aria-label="移动端导航">
          <router-link
            v-for="item in primaryNav"
            :key="item.key"
            :to="item.to"
            :class="{ active: isActive(item.key) }"
            @click="mobileOpen = false"
          >
            {{ item.label }}
            <span aria-hidden="true">→</span>
          </router-link>
        </nav>
        <div v-if="store.isAdmin" class="mobile-group">
          <span class="mobile-label">切换工作区</span>
          <router-link :to="isAdminWorkspace ? '/' : '/admin'" @click="mobileOpen = false">
            {{ isAdminWorkspace ? '进入用户端' : '进入管理后台' }}
          </router-link>
        </div>
        <button class="mobile-logout" type="button" @click="onCommand('logout')">退出登录</button>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '../stores/user'

const store = useUserStore()
const route = useRoute()
const router = useRouter()
const mobileOpen = ref(false)

const userNav = [
  { key: 'problems', label: '题库', to: '/' },
  { key: 'coach', label: '错题', to: '/diagnosis' },
  { key: 'analytics', label: '学情分析', to: '/analytics' },
  { key: 'recommendation', label: '推荐', to: '/recommendation' },
]

const adminNav = [
  { key: 'admin-overview', label: '后台概览', to: '/admin' },
  { key: 'admin-problems', label: '题目管理', to: '/admin/problems' },
  { key: 'admin-tags', label: '知识点管理', to: '/admin/tags' },
  { key: 'admin-users', label: '用户管理', to: '/admin/users' },
]

const displayName = computed(() => store.user?.nickname || store.user?.username || '我')
const userInitial = computed(() => displayName.value.slice(0, 1).toUpperCase())
const isWorkspace = computed(() => route.name === 'problem-detail')
const isCatalog = computed(() => route.name === 'problem-list')
const isProfile = computed(() => route.name === 'profile')
const isAdminWorkspace = computed(() => store.isAdmin && route.path.startsWith('/admin'))
const primaryNav = computed(() => isAdminWorkspace.value ? adminNav : userNav)
const homeTarget = computed(() => store.isAdmin ? '/admin' : '/')

function isActive(key) {
  if (key === 'admin-overview') return route.name === 'admin-dashboard'
  if (key === 'admin-problems') return route.name === 'admin-problems'
  if (key === 'admin-tags') return route.name === 'admin-tags'
  if (key === 'admin-users') return route.name === 'admin-users'
  if (key === 'problems') return route.path === '/' || route.path.startsWith('/problems/')
  if (key === 'coach') return route.path.startsWith('/diagnosis')
  if (key === 'analytics') return route.path.startsWith('/analytics')
  if (key === 'recommendation') return route.path.startsWith('/recommendation')
  return false
}

async function onCommand(command) {
  mobileOpen.value = false
  if (command === 'profile') {
    router.push('/profile')
    return
  }
  if (command === 'admin') {
    router.push('/admin')
    return
  }
  if (command === 'user-home') {
    router.push('/')
    return
  }
  if (command === 'logout') {
    await store.logout()
    await router.push('/login')
  }
}

function onKeydown(event) {
  const target = event.target
  const isTyping = target instanceof HTMLElement && (target.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName))
  if (event.key === '/' && !isTyping && !isAdminWorkspace.value && !route.meta.public) {
    event.preventDefault()
    router.push({ path: '/', query: { focus: 'search' } })
  }
}

watch(() => route.fullPath, () => { mobileOpen.value = false })
onMounted(() => {
  store.fetchMe().catch(() => {})
  window.addEventListener('keydown', onKeydown)
})
onUnmounted(() => window.removeEventListener('keydown', onKeydown))
</script>

<style scoped>
.app-shell {
  min-height: 100vh;
  background: var(--cl-bg);
}

.topbar {
  position: sticky;
  z-index: 30;
  top: 0;
  height: var(--cl-header-height);
  border-bottom: 1px solid #e5e5e5;
  background: #fff;
}

.topbar-inner {
  display: flex;
  width: min(1140px, calc(100% - 48px));
  height: 100%;
  margin: 0 auto;
  align-items: center;
  gap: 28px;
}

.workspace-topbar .topbar-inner {
  width: calc(100% - 28px);
  max-width: none;
}

.brand {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 10px;
}

.brand-mark {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  border-radius: 0;
  color: #ffa116;
  background: transparent;
}

.brand-mark svg {
  width: 22px;
  height: 22px;
}

.brand-copy {
  display: grid;
  line-height: 1.05;
}

.brand-copy strong {
  color: #262626;
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.045em;
}


.desktop-nav {
  display: flex;
  height: 100%;
  align-items: stretch;
  gap: 2px;
}

.nav-link {
  position: relative;
  display: grid;
  padding: 0 13px;
  place-items: center;
  color: #525252;
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
  transition: color 0.16s ease;
}

.nav-link::after {
  position: absolute;
  right: 13px;
  bottom: -1px;
  left: 13px;
  height: 2px;
  border-radius: 2px 2px 0 0;
  background: #262626;
  content: '';
  opacity: 0;
  transform: scaleX(0.35);
  transition: opacity 0.16s ease, transform 0.16s ease;
}

.nav-link:hover,
.nav-link.active {
  color: #111;
}

.nav-link.active::after {
  opacity: 1;
  transform: scaleX(1);
}

.topbar-actions {
  display: flex;
  min-width: 0;
  margin-left: auto;
  align-items: center;
  gap: 10px;
}

.workspace-switch {
  display: inline-flex;
  height: 30px;
  padding: 0 10px;
  align-items: center;
  border: 1px solid var(--cl-border);
  border-radius: 8px;
  color: #4f4f4f;
  background: #f5f5f5;
  font-size: 12px;
  font-weight: 650;
  white-space: nowrap;
}

.workspace-switch:hover {
  border-color: #d8d8d8;
  color: #262626;
  background: #ededed;
}

.user-trigger,
.menu-trigger {
  display: inline-flex;
  padding: 0;
  align-items: center;
  border: 0;
  color: #394251;
  background: transparent;
  cursor: pointer;
}

.user-trigger {
  gap: 8px;
}

.user-name {
  max-width: 90px;
  overflow: hidden;
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-trigger svg {
  width: 15px;
  height: 15px;
  color: #737373;
}

.menu-trigger {
  display: none;
  width: 36px;
  height: 36px;
  justify-content: center;
  border: 1px solid var(--cl-border);
  border-radius: 7px;
}

.menu-trigger svg {
  width: 20px;
  height: 20px;
}

.app-main {
  min-height: calc(100vh - var(--cl-header-height));
}

.workspace-main {
  height: calc(100dvh - var(--cl-header-height));
  overflow: hidden;
}

.standard-content {
  width: min(1140px, calc(100% - 48px));
  margin: 0 auto;
  padding: 24px 0 56px;
}

.mobile-panel {
  display: flex;
  min-height: 100%;
  padding: 10px 0;
  flex-direction: column;
}

.mobile-profile {
  display: flex;
  padding: 10px 4px 22px;
  align-items: center;
  gap: 12px;
  border-bottom: 1px solid var(--cl-border);
}

.mobile-profile div {
  display: grid;
  min-width: 0;
}

.mobile-profile strong {
  font-size: 15px;
}

.mobile-profile span {
  overflow: hidden;
  color: var(--cl-text-secondary);
  font-size: 12px;
  text-overflow: ellipsis;
}

.mobile-nav {
  display: grid;
  padding: 14px 0;
}

.mobile-nav a,
.mobile-group a {
  display: flex;
  min-height: 46px;
  padding: 0 12px;
  align-items: center;
  justify-content: space-between;
  border-radius: 7px;
  color: #3f4753;
  font-weight: 550;
}

.mobile-nav a.active {
  color: #262626;
  background: #f2f3f4;
}

.mobile-group {
  display: grid;
  padding: 16px 0;
  border-top: 1px solid var(--cl-border);
}

.mobile-label {
  padding: 0 12px 7px;
  color: var(--cl-text-muted);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.mobile-logout {
  min-height: 42px;
  margin-top: auto;
  border: 1px solid var(--cl-border);
  border-radius: 7px;
  color: var(--cl-danger);
  background: #fff;
  cursor: pointer;
}

@media (max-width: 1040px) {
  .topbar-inner {
    gap: 20px;
  }

  .nav-link {
    padding: 0 9px;
    font-size: 13px;
  }
}

@media (max-width: 850px) {
  .desktop-nav,
  .user-trigger {
    display: none;
  }

  .menu-trigger {
    display: inline-flex;
  }

  .topbar-inner {
    width: min(100% - 28px, 1140px);
  }

  .workspace-main {
    height: auto;
    overflow: visible;
  }

  .standard-content {
    width: min(100% - 28px, 1140px);
    padding: 24px 0 40px;
  }
}
</style>
