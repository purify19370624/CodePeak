<template>
  <div class="admin-list-page">
    <section class="admin-card">
    <div class="bar">
      <el-input v-model="keyword" placeholder="用户名或昵称" clearable class="search" @keyup.enter="search" @clear="search" />
      <el-button type="primary" @click="search">搜索</el-button>
    </div>

    <el-table :data="rows" border v-loading="loading">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="username" label="用户名" min-width="120" />
      <el-table-column prop="nickname" label="昵称" min-width="120" />
      <el-table-column prop="email" label="邮箱" min-width="180" />
      <el-table-column label="角色" min-width="140">
        <template #default="{ row }">
          <el-tag v-for="code in row.roles" :key="code" :type="code === 'ADMIN' ? 'danger' : 'info'" class="tag">
            {{ code }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tooltip v-if="isAdminAccount(row)" content="管理员账号状态不可修改" placement="top">
            <span class="state state-readonly">{{ row.status === 0 ? '正常' : '禁用' }}</span>
          </el-tooltip>
          <template v-else>
            <el-switch :model-value="row.status === 0" :loading="row._busy" @change="(v) => toggle(row, v)" />
            <span class="state">{{ row.status === 0 ? '正常' : '禁用' }}</span>
          </template>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="注册时间" min-width="170" />
      <el-table-column label="操作" width="90" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.id !== userStore.user?.id && !row.roles?.includes('ADMIN')"
            link
            type="danger"
            :loading="deletingId === row.id"
            @click="remove(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      layout="total, prev, pager, next"
      :total="total"
      :page-size="pageSize"
      :current-page="pageNum"
      @current-change="changePage"
    />
    </section>

  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { deleteUser, listUsers, setUserStatus } from '../../api/user'
import { useUserStore } from '../../stores/user'
import { useScrollPreserver } from '../../utils/scroll'

const rows = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const loading = ref(false)
const deletingId = ref(null)
const userStore = useUserStore()
const { preserveScroll } = useScrollPreserver()

async function load() {
  loading.value = true
  try {
    const page = await listUsers({ pageNum: pageNum.value, pageSize: pageSize.value, keyword: keyword.value })
    rows.value = page.records
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

function isAdminAccount(row) {
  return row.roles?.includes('ADMIN') ?? false
}

async function changePage(page) {
  pageNum.value = page
  await preserveScroll(load)
}

async function toggle(row, enabled) {
  if (isAdminAccount(row)) return
  row._busy = true
  try {
    await setUserStatus(row.id, enabled ? 0 : 1)
    row.status = enabled ? 0 : 1
    ElMessage.success(enabled ? '已启用' : '已禁用')
  } finally {
    row._busy = false
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `确定永久删除用户「${row.username}」？该用户的资料、会话、提交、题解、收藏、学习记录及相关缓存将全部删除，且无法恢复。`,
      '删除用户',
      {
        type: 'warning',
        confirmButtonText: '确认永久删除',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  deletingId.value = row.id
  try {
    await deleteUser(row.id)
    ElMessage.success('用户已永久删除')
    if (rows.value.length === 1 && pageNum.value > 1) pageNum.value -= 1
    await load()
  } finally {
    deletingId.value = null
  }
}

onMounted(async () => {
  await load()
})
</script>

<style scoped>
.admin-card { padding: 18px; border: 1px solid #e8edf7; border-radius: 16px; background: #fff; box-shadow: 0 10px 32px rgba(45,79,145,.07); }
.bar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
  padding: 12px;
  border: 1px solid #edf1f8;
  border-radius: 12px;
  background: #f8faff;
}
.search {
  width: 240px;
}
.tag {
  margin-right: 4px;
}
.state {
  margin-left: 8px;
  font-size: 12px;
}
.state-readonly {
  margin-left: 0;
  color: #7b8493;
  cursor: not-allowed;
}
.pager {
  margin-top: 12px;
}
</style>
