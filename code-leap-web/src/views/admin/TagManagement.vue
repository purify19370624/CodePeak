<template>
  <div class="admin-list-page">
    <section class="admin-card">
    <div class="bar">
      <h3 class="title">知识点标签</h3>
      <span class="spacer" />
      <el-button type="primary" @click="openCreate">新增知识点</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="name" label="名称" min-width="160" />
      <el-table-column prop="description" label="说明" min-width="240">
        <template #default="{ row }">{{ row.description || '-' }}</template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="180" />
      <el-table-column label="操作" width="140">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    </section>

    <el-dialog v-model="dialog" :title="editingId ? '编辑知识点' : '新增知识点'" width="440px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="60px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" maxlength="50" show-word-limit />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { nextTick, onMounted, reactive, ref } from 'vue'
import { createTag, deleteTag, listTags, updateTag } from '../../api/problem'

const rows = ref([])
const loading = ref(false)
const dialog = ref(false)
const editingId = ref(null)
const saving = ref(false)
const formRef = ref()
const form = reactive({ name: '', description: '' })
const rules = {
  name: [{ required: true, message: '请输入知识点名称', trigger: 'blur' }],
}

async function load() {
  loading.value = true
  try {
    rows.value = await listTags()
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { name: '', description: '' })
  dialog.value = true
  nextTick(() => formRef.value?.clearValidate())
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, { name: row.name, description: row.description ?? '' })
  dialog.value = true
  nextTick(() => formRef.value?.clearValidate())
}

async function save() {
  if (!(await formRef.value.validate().catch(() => false))) return
  const payload = { name: form.name.trim(), description: form.description }
  saving.value = true
  try {
    if (editingId.value) {
      await updateTag(editingId.value, payload)
    } else {
      await createTag(payload)
    }
    ElMessage.success('已保存')
    dialog.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除知识点「${row.name}」？删除后题目上的该知识点会一并移除。`,
      '删除知识点',
      { type: 'warning' },
    )
  } catch {
    return
  }
  await deleteTag(row.id)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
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
.title {
  margin: 0;
  font-size: 16px;
}
.spacer {
  flex: 1;
}
</style>
