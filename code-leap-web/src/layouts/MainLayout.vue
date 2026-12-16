<template>
  <el-container class="layout">
    <el-aside width="200px">
      <el-menu router :default-active="$route.path">
        <el-menu-item index="/">题库</el-menu-item>
        <el-menu-item index="/submissions">提交记录</el-menu-item>
        <el-menu-item index="/diagnosis">错因诊断</el-menu-item>
        <el-menu-item index="/analytics">学情分析</el-menu-item>
        <el-menu-item index="/recommendation">推荐</el-menu-item>
        <el-menu-item v-if="store.isAdmin" index="/admin/problems">题目管理</el-menu-item>
        <el-menu-item v-if="store.isAdmin" index="/admin/tags">知识点管理</el-menu-item>
        <el-menu-item v-if="store.isAdmin" index="/admin/users">用户管理</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <span class="title">CodeLeap</span>
        <el-dropdown @command="onCommand">
          <span class="user">
            <el-avatar :size="28" :src="store.user?.avatar">
              {{ (store.user?.nickname || store.user?.username || 'U').slice(0, 1).toUpperCase() }}
            </el-avatar>
            {{ store.user?.nickname || store.user?.username }}
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile">个人中心</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '../stores/user'

const store = useUserStore()
const router = useRouter()

onMounted(() => {
  // 先用本地摘要渲染页面，再后台核对账号状态和角色。
  store.fetchMe().catch(() => {})
})

async function onCommand(command) {
  if (command === 'profile') {
    router.push('/profile')
    return
  }
  await store.logout()
  await router.push('/login')
}
</script>

<style scoped>
.layout {
  min-height: 100vh;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--el-border-color-light);
}
.title {
  font-weight: 600;
}
.user {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  color: var(--el-color-primary);
}
</style>
