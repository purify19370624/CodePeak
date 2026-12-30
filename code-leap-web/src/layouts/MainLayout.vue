<template>
  <div v-if="isAdminWorkspace" class="admin-shell">
    <aside class="admin-sidebar">
      <router-link class="admin-brand" to="/admin">
        <span class="admin-brand-mark">‹/›</span>
        <strong>CodeLeap</strong>
      </router-link>
      <nav class="admin-side-nav" aria-label="管理后台导航">
        <router-link
          v-for="item in adminNav"
          :key="item.key"
          :to="item.to"
          :class="{ active: isActive(item.key) }"
        >
          <span class="admin-nav-icon" aria-hidden="true">
            <svg v-if="item.key === 'admin-overview'" viewBox="0 0 20 20" fill="none"><path d="m3 10 7-6 7 6M5 9v8h10V9" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round"/></svg>
            <svg v-else-if="item.key === 'admin-problems'" viewBox="0 0 20 20" fill="none"><path d="m10 2 7 4-7 4-7-4 7-4Zm-7 8 7 4 7-4M3 14l7 4 7-4" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round"/></svg>
            <svg v-else-if="item.key === 'admin-tags'" viewBox="0 0 20 20" fill="none"><path d="M3 5h14v10H3zM6 8h8M6 11h5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round"/></svg>
            <svg v-else-if="item.key === 'admin-monitor'" viewBox="0 0 20 20" fill="none"><path d="M2.5 10h3l1.7-4.2 3.1 8.4 2-4.2h5.2" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg>
            <svg v-else viewBox="0 0 20 20" fill="none"><circle cx="8" cy="7" r="3" stroke="currentColor" stroke-width="1.6"/><path d="M3 17c.4-3 2.1-5 5-5s4.6 2 5 5m2-9h3M16.5 5.5v3" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg>
          </span>
          <span>{{ item.label }}</span>
        </router-link>
      </nav>
      <div class="admin-sidebar-art" aria-hidden="true">
        <span class="art-cube cube-one" /><span class="art-cube cube-two" />
        <span class="art-laptop"><b>‹/›</b></span>
      </div>
    </aside>

    <div class="admin-stage">
      <header class="admin-topbar">
        <div class="admin-breadcrumb">
          <router-link to="/admin" aria-label="后台概览">⌂</router-link>
          <span>/</span><span>后台管理</span><span>/</span><strong>{{ adminPageMeta[0] }}</strong>
        </div>
        <div class="admin-top-actions">
          <el-dropdown trigger="click" @command="onCommand">
            <button class="admin-account-button" type="button">
              <el-avatar :size="32" :src="store.user?.avatar">{{ userInitial }}</el-avatar>
              <span>{{ displayName }}</span>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>
      <main class="admin-content">
        <section class="admin-page-heading">
          <div class="admin-page-icon" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none"><path d="m12 3 8 4.5-8 4.5-8-4.5L12 3Zm-8 9 8 4.5 8-4.5M4 16.5 12 21l8-4.5" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/></svg>
          </div>
          <div><h1>{{ adminPageMeta[0] }}</h1><p>{{ adminPageMeta[1] }}</p></div>
        </section>
        <router-view />
      </main>
    </div>
  </div>

  <div v-else class="app-shell">
    <header v-if="!isCatalog && !isProfile" class="topbar" :class="{ 'workspace-topbar': isWorkspace }">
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
          <a
            v-if="store.isAdmin"
            class="workspace-switch"
            :href="adminPortalUrl('/admin')"
          >
            管理后台
          </a>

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

    <main class="app-main" :class="{ 'workspace-main': isWorkspace, 'profile-main': isProfile }">
      <router-view v-if="isWorkspace || isCatalog || isProfile" />
      <div v-else class="standard-content">
        <router-view />
      </div>
    </main>

    <el-drawer v-if="!isCatalog && !isProfile" v-model="mobileOpen" direction="rtl" size="min(86vw, 330px)" :with-header="false">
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
          <a :href="adminPortalUrl('/admin')">进入管理后台</a>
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
import { adminPortalUrl, isAdminPortal } from '../utils/portal'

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
  { key: 'admin-monitor', label: '运行监控', to: '/admin/monitor' },
]

const adminPageMeta = computed(() => ({
  'admin-dashboard': ['后台概览', '查看题库、用户与知识点数据'],
  'admin-problems': ['题目管理', '管理题目、设置题目属性与发布状态'],
  'admin-tags': ['知识点管理', '维护题目分类与知识点标签'],
  'admin-users': ['用户管理', '管理账号状态与用户信息'],
  'admin-monitor': ['运行监控', '查看服务健康、资源使用与判题负载'],
}[route.name] || ['后台管理', '管理 CodeLeap 平台内容']))

const displayName = computed(() => store.user?.nickname || store.user?.username || '我')
const userInitial = computed(() => displayName.value.slice(0, 1).toUpperCase())
const isWorkspace = computed(() => route.name === 'problem-detail')
const isCatalog = computed(() => route.name === 'problem-list')
const isProfile = computed(() => route.name === 'profile')
const isAdminWorkspace = computed(() => store.isAdmin && route.path.startsWith('/admin'))
const primaryNav = computed(() => isAdminWorkspace.value ? adminNav : userNav)
const homeTarget = computed(() => '/')

function isActive(key) {
  if (key === 'admin-overview') return route.name === 'admin-dashboard'
  if (key === 'admin-problems') return route.name === 'admin-problems'
  if (key === 'admin-tags') return route.name === 'admin-tags'
  if (key === 'admin-users') return route.name === 'admin-users'
  if (key === 'admin-monitor') return route.name === 'admin-monitor'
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
    window.location.assign(adminPortalUrl('/admin'))
    return
  }
  if (command === 'logout') {
    await store.logout()
    await router.push(isAdminPortal() ? '/admin/login' : '/login')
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
.admin-shell {
  display: flex;
  min-height: 100vh;
  color: #26334a;
  background: #f4f7fd;
}
.admin-sidebar {
  position: sticky;
  z-index: 10;
  top: 0;
  display: flex;
  width: 238px;
  height: 100vh;
  padding: 22px 14px 18px;
  flex: 0 0 auto;
  flex-direction: column;
  border-right: 1px solid #e4eaf5;
  background:
    radial-gradient(circle at 15% 86%, rgba(116, 157, 255, .15), transparent 25%),
    linear-gradient(180deg, #f8fbff 0%, #eef4ff 100%);
  overflow: hidden;
}
.admin-brand {
  display: flex;
  height: 48px;
  padding: 0 12px;
  align-items: center;
  gap: 10px;
  color: #192338;
}
.admin-brand-mark {
  color: #1677ff;
  font-size: 27px;
  font-weight: 800;
  letter-spacing: -5px;
  transform: translateX(-3px);
}
.admin-brand strong { font-size: 22px; letter-spacing: -.04em; }
.admin-side-nav {
  display: grid;
  margin-top: 24px;
  gap: 8px;
}
.admin-side-nav a {
  position: relative;
  display: flex;
  min-height: 52px;
  padding: 0 18px;
  align-items: center;
  gap: 12px;
  border-radius: 12px;
  color: #48546a;
  font-size: 15px;
  font-weight: 600;
  transition: .18s ease;
}
.admin-side-nav a:hover { color: #176de5; background: rgba(255,255,255,.72); }
.admin-side-nav a.active {
  color: #176de5;
  background: linear-gradient(90deg, #e7f0ff, #f4f8ff);
  box-shadow: inset 0 0 0 1px rgba(56, 125, 255, .08);
}
.admin-side-nav a.active::after {
  position: absolute;
  top: 10px;
  right: -14px;
  bottom: 10px;
  width: 3px;
  border-radius: 3px 0 0 3px;
  background: #1677ff;
  content: '';
}
.admin-nav-icon { display: grid; width: 23px; height: 23px; place-items: center; }
.admin-nav-icon svg { width: 21px; height: 21px; }
.admin-sidebar-art {
  position: relative;
  height: 190px;
  margin-top: auto;
  flex: 0 0 auto;
}
.art-laptop {
  position: absolute;
  right: 28px;
  bottom: 20px;
  display: grid;
  width: 112px;
  height: 72px;
  place-items: center;
  border: 5px solid #dce8ff;
  border-bottom-width: 9px;
  border-radius: 10px;
  color: #fff;
  background: linear-gradient(145deg, #68a5ff, #3978ee);
  box-shadow: 0 12px 20px rgba(55, 113, 225, .22);
  transform: rotate(-9deg) skewY(3deg);
}
.art-laptop b { font-size: 30px; letter-spacing: -4px; }
.art-cube { position: absolute; border: 1px solid #c9dcff; background: rgba(143, 180, 255, .18); transform: rotate(28deg); }
.cube-one { top: 36px; left: 35px; width: 26px; height: 26px; }
.cube-two { top: 72px; right: 16px; width: 15px; height: 15px; }
.admin-stage { min-width: 0; flex: 1; }
.admin-topbar {
  display: flex;
  height: 64px;
  padding: 0 28px;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid rgba(222, 230, 244, .85);
  background: rgba(248, 251, 255, .93);
  backdrop-filter: blur(14px);
}
.admin-breadcrumb { display: flex; align-items: center; gap: 10px; color: #7b879c; font-size: 14px; }
.admin-breadcrumb a { color: #176de5; font-size: 20px; }
.admin-breadcrumb strong { color: #25334d; font-weight: 650; }
.admin-top-actions { display: flex; align-items: center; gap: 12px; }
.admin-account-button { display: inline-flex; padding: 3px 6px; align-items: center; gap: 8px; border: 0; color: #354158; background: transparent; cursor: pointer; font-weight: 600; }
.admin-content {
  min-height: calc(100vh - 64px);
  padding: 0 24px 34px;
  background:
    linear-gradient(125deg, rgba(233, 241, 255, .92), rgba(247, 250, 255, .75) 48%, rgba(236, 244, 255, .8)),
    radial-gradient(circle at 80% 5%, rgba(92, 145, 255, .16), transparent 26%);
}
.admin-page-heading {
  position: relative;
  display: flex;
  min-height: 104px;
  max-width: 100%;
  align-items: center;
  gap: 15px;
  overflow: hidden;
}
.admin-page-heading::after {
  position: absolute;
  top: 12px;
  right: 9%;
  color: rgba(45, 107, 224, .12);
  content: '‹/›';
  font-size: 72px;
  font-weight: 900;
  letter-spacing: -10px;
  transform: rotate(-8deg);
}
.admin-page-icon { display: grid; width: 48px; height: 48px; place-items: center; border-radius: 13px; color: #3d82f4; background: linear-gradient(145deg, #dbe9ff, #f4f8ff); box-shadow: 0 8px 18px rgba(68, 126, 234, .16); }
.admin-page-icon svg { width: 30px; height: 30px; }
.admin-page-heading h1 { margin: 0 0 4px; color: #17243b; font-size: 28px; letter-spacing: -.03em; }
.admin-page-heading p { margin: 0; color: #66758e; font-size: 14px; }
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
  text-decoration: none;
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

.profile-main {
  min-height: 100dvh;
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

@media (max-width: 980px) {
  .admin-sidebar { width: 82px; padding-inline: 10px; }
  .admin-brand { padding: 0; justify-content: center; }
  .admin-brand strong, .admin-side-nav a > span:last-child { display: none; }
  .admin-side-nav a { padding: 0; justify-content: center; }
  .admin-side-nav a.active::after { right: -10px; }
  .admin-sidebar-art { display: none; }
  .admin-topbar { padding: 0 18px; }
  .admin-content { padding-inline: 16px; }
}

@media (max-width: 680px) {
  .admin-shell { display: block; }
  .admin-sidebar { position: sticky; width: 100%; height: auto; padding: 10px 12px; flex-direction: row; align-items: center; overflow-x: auto; }
  .admin-brand { height: 40px; margin-right: 8px; }
  .admin-brand strong { display: block; font-size: 18px; }
  .admin-side-nav { display: flex; margin: 0; gap: 4px; }
  .admin-side-nav a { min-height: 40px; padding: 0 12px; }
  .admin-side-nav a > span:last-child { display: inline; }
  .admin-side-nav a.active::after { display: none; }
  .admin-topbar { height: 54px; padding: 0 12px; }
  .admin-account-button span { display: none; }
  .admin-content { min-height: 0; padding: 0 10px 24px; }
  .admin-page-heading { min-height: 86px; }
  .admin-page-heading::after { display: none; }
  .admin-page-heading h1 { font-size: 23px; }
}
</style>
