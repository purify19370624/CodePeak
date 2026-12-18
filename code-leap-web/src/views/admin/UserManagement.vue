<template>
  <div>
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
          <el-switch :model-value="row.status === 0" :loading="row._busy" @change="(v) => toggle(row, v)" />
          <span class="state">{{ row.status === 0 ? '正常' : '禁用' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="注册时间" min-width="170" />
      <el-table-column label="操作" width="120">
        <template #default="{ row }">
          <el-button link type="primary" @click="openRoles(row)">分配角色</el-button>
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

    <el-dialog v-model="dialog" title="分配角色" width="360px">
      <el-checkbox-group v-model="selected">
        <el-checkbox v-for="role in roles" :key="role.roleCode" :value="role.roleCode">
          {{ role.roleCode }} - {{ role.roleName }}
        </el-checkbox>
      </el-checkbox-group>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitRoles">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { assignRoles, listRoles, listUsers, setUserStatus } from '../../api/user'
import { useScrollPreserver } from '../../utils/scroll'

const rows = ref([])
const roles = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const loading = ref(false)
const saving = ref(false)
const dialog = ref(false)
const selected = ref([])
const editing = ref(null)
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

async function changePage(page) {
  pageNum.value = page
  await preserveScroll(load)
}

async function toggle(row, enabled) {
  row._busy = true
  try {
    await setUserStatus(row.id, enabled ? 0 : 1)
    row.status = enabled ? 0 : 1
    ElMessage.success(enabled ? '已启用' : '已禁用')
  } finally {
    row._busy = false
  }
}

function openRoles(row) {
  editing.value = row
  selected.value = [...row.roles]
  dialog.value = true
}

async function submitRoles() {
  saving.value = true
  try {
    await assignRoles(editing.value.id, selected.value)
    ElMessage.success('角色已更新')
    dialog.value = false
    load()
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  roles.value = await listRoles()
  await load()
})
</script>

<style scoped>
.bar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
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
.pager {
  margin-top: 12px;
}
</style>
