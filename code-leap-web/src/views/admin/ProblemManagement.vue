<template>
  <div>
    <div class="bar">
      <el-input
        v-model="keyword"
        placeholder="题目标题"
        clearable
        class="search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-button type="primary" @click="search">搜索</el-button>
      <el-button @click="router.push('/admin/tags')">知识点管理</el-button>
      <span class="spacer" />
      <el-button type="primary" @click="openCreate">新建题目</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="title" label="标题" min-width="200" />
      <el-table-column label="难度" width="90">
        <template #default="{ row }">
          <el-tag :type="difficultyOf(row.difficulty).type">{{ difficultyOf(row.difficulty).label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="题型" width="100">
        <template #default="{ row }">{{ typeLabel(row.type) }}</template>
      </el-table-column>
      <el-table-column label="知识点" min-width="180">
        <template #default="{ row }">
          <el-tag v-for="tag in row.tags" :key="tag.id" type="info" class="tag">{{ tag.name }}</el-tag>
          <span v-if="!row.tags.length" class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="primary" @click="openCases(row)">测试用例</el-button>
          <el-button link type="danger" @click="removeProblem(row)">删除</el-button>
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

    <el-dialog
      v-model="dialog"
      class="problem-dialog"
      :title="editingId ? '编辑题目' : '新建题目'"
      width="880px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="200" show-word-limit />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="难度" prop="difficulty">
              <el-select v-model="form.difficulty" class="full">
                <el-option v-for="item in DIFFICULTIES" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="题型" prop="type">
              <el-select v-model="form.type" class="full">
                <el-option v-for="item in PROBLEM_TYPES" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="知识点">
              <el-select v-model="form.tagIds" multiple filterable class="full" placeholder="可多选">
                <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.id" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="时间复杂度">
              <el-select v-model="form.timeComplexity" clearable placeholder="请选择" class="full">
                <el-option v-for="item in COMPLEXITIES" :key="item" :label="item" :value="item" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="空间复杂度">
              <el-select v-model="form.spaceComplexity" clearable placeholder="请选择" class="full">
                <el-option v-for="item in COMPLEXITIES" :key="item" :label="item" :value="item" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="时间限制">
              <el-input-number v-model="form.timeLimitMs" :min="100" :max="10000" :step="100" class="full" />
              <span class="unit">ms</span>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="内存限制">
              <el-input-number v-model="form.memoryLimitMb" :min="16" :max="1024" :step="16" class="full" />
              <span class="unit">MB</span>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="题目描述">
          <el-input v-model="form.description" type="textarea" :rows="5" />
        </el-form-item>
        <el-form-item label="输入说明">
          <el-input v-model="form.inputDesc" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="输出说明">
          <el-input v-model="form.outputDesc" type="textarea" :rows="3" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="样例输入">
              <el-input v-model="form.sampleInput" type="textarea" :rows="4" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="样例输出">
              <el-input v-model="form.sampleOutput" type="textarea" :rows="4" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="参考答案" prop="referenceAnswer">
          <el-input
            v-model="form.referenceAnswer"
            type="textarea"
            :rows="5"
            placeholder="填写解题思路、时间复杂度和空间复杂度"
          />
        </el-form-item>
        <el-form-item label="五语言答案">
          <div class="templates">
            <el-tabs v-model="answerLanguage">
              <el-tab-pane v-for="item in JUDGE_LANGUAGES" :key="item.value" :label="item.label" :name="item.value">
                <el-input
                  v-model="form.referenceSolutions[item.value]"
                  type="textarea"
                  :rows="12"
                  :placeholder="`${item.label} 完整参考代码`"
                />
              </el-tab-pane>
            </el-tabs>
            <p class="hint">每种语言都必须提供可运行的完整参考方法代码。</p>
          </div>
        </el-form-item>
        <el-form-item label="代码模板">
          <div class="templates">
            <div v-for="item in form.templates" :key="item.language" class="template">
              <div class="template-head">
                <strong>{{ languageLabel(item.language) }}</strong>
              </div>
              <el-input v-model="item.code" type="textarea" :rows="5" placeholder="该语言的示例代码" />
            </div>
            <p class="hint">编程题必须为 C++、Java、Python、Rust 和 JavaScript 提供示例代码。</p>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveProblem">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="caseDialog" :title="`测试用例${caseProblem ? '：' + caseProblem.title : ''}`" width="820px">
      <div class="case-bar">
        <el-button type="primary" @click="openCaseForm()">新增用例</el-button>
        <el-button @click="importDialog = true">批量导入</el-button>
      </div>
      <el-table v-loading="caseLoading" :data="cases" border max-height="420">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="输入" min-width="220">
          <template #default="{ row }"><pre class="cell">{{ row.input || '（空）' }}</pre></template>
        </el-table-column>
        <el-table-column label="输出" min-width="220">
          <template #default="{ row }"><pre class="cell">{{ row.output || '（空）' }}</pre></template>
        </el-table-column>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button link type="primary" @click="openCaseForm(row)">编辑</el-button>
            <el-button link type="danger" @click="removeCase(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog v-model="caseFormDialog" :title="caseForm.id ? '编辑用例' : '新增用例'" width="620px" append-to-body>
      <el-form label-width="60px">
        <el-form-item label="输入">
          <el-input v-model="caseForm.input" type="textarea" :rows="6" />
        </el-form-item>
        <el-form-item label="输出">
          <el-input v-model="caseForm.output" type="textarea" :rows="6" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="caseFormDialog = false">取消</el-button>
        <el-button type="primary" :loading="caseSaving" @click="saveCase">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importDialog" title="批量导入用例" width="700px" append-to-body>
      <p class="hint">
        每个用例的输入和输出之间用单独一行 <code>---</code> 分隔，用例之间用单独一行 <code>===</code> 分隔。
      </p>
      <el-input v-model="importText" type="textarea" :rows="12" placeholder="1 2&#10;---&#10;3&#10;===&#10;4 5&#10;---&#10;9" />
      <template #footer>
        <el-button @click="importDialog = false">取消</el-button>
        <el-button type="primary" :loading="importing" @click="importCases">导入</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  addTestCase,
  createProblem,
  deleteProblem,
  deleteTestCase,
  getProblem,
  importTestCases,
  listProblems,
  listTags,
  listTestCases,
  updateProblem,
  updateTestCase,
} from '../../api/problem'
import { getAdminAnswer } from '../../api/answer'
import {
  DIFFICULTIES,
  PROBLEM_TYPES,
  COMPLEXITIES,
  JUDGE_LANGUAGES,
  DEFAULT_CODE_TEMPLATES,
  difficultyOf,
  typeLabel,
  languageLabel,
} from '../../utils/problem'

const router = useRouter()

const rows = ref([])
const tags = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const loading = ref(false)

const dialog = ref(false)
const editingId = ref(null)
const answerLanguage = ref('cpp')
const saving = ref(false)
const formRef = ref()
const form = reactive(blankForm())
const rules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  difficulty: [{ required: true, message: '请选择难度', trigger: 'change' }],
  type: [{ required: true, message: '请选择题型', trigger: 'change' }],
  referenceAnswer: [{ required: true, message: '请输入参考答案', trigger: 'blur' }],
}

const caseDialog = ref(false)
const caseProblem = ref(null)
const cases = ref([])
const caseLoading = ref(false)
const caseFormDialog = ref(false)
const caseSaving = ref(false)
const caseForm = reactive({ id: null, input: '', output: '' })
const importDialog = ref(false)
const importText = ref('')
const importing = ref(false)

function blankForm() {
  return {
    title: '',
    difficulty: 1,
    type: 'PROGRAMMING',
    description: '',
    inputDesc: '',
    outputDesc: '',
    sampleInput: '',
    sampleOutput: '',
    timeComplexity: '',
    spaceComplexity: '',
    timeLimitMs: 1000,
    memoryLimitMb: 256,
    tagIds: [],
    templates: requiredTemplates(),
    referenceAnswer: '',
    referenceSolutions: blankReferenceSolutions(),
  }
}

function blankReferenceSolutions() {
  return Object.fromEntries(JUDGE_LANGUAGES.map(({ value }) => [value, '']))
}

function requiredTemplates(existing = []) {
  return JUDGE_LANGUAGES.map(({ value }) => {
    const current = existing.find((item) => item.language === value)
    return {
      language: value,
      code: current?.code || DEFAULT_CODE_TEMPLATES[value],
    }
  })
}

async function load() {
  loading.value = true
  try {
    const page = await listProblems({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: keyword.value || undefined,
    })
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

function changePage(page) {
  pageNum.value = page
  load()
}

function openCreate() {
  editingId.value = null
  answerLanguage.value = 'cpp'
  Object.assign(form, blankForm())
  dialog.value = true
  nextTick(() => formRef.value?.clearValidate())
}

async function openEdit(row) {
  const [detail, answer] = await Promise.all([
    getProblem(row.id),
    getAdminAnswer(row.id).catch(() => null),
  ])
  editingId.value = detail.id
  Object.assign(form, {
    title: detail.title,
    difficulty: detail.difficulty,
    type: detail.type,
    description: detail.description ?? '',
    inputDesc: detail.inputDesc ?? '',
    outputDesc: detail.outputDesc ?? '',
    sampleInput: detail.sampleInput ?? '',
    sampleOutput: detail.sampleOutput ?? '',
    timeComplexity: detail.timeComplexity ?? '',
    spaceComplexity: detail.spaceComplexity ?? '',
    timeLimitMs: detail.timeLimitMs ?? 1000,
    memoryLimitMb: detail.memoryLimitMb ?? 256,
    tagIds: detail.tags.map((tag) => tag.id),
    templates: requiredTemplates(detail.templates),
    referenceAnswer: answer?.content ?? '',
    referenceSolutions: Object.fromEntries(
      JUDGE_LANGUAGES.map(({ value }) => [value, answer?.solutions?.[value] ?? '']),
    ),
  })
  answerLanguage.value = 'cpp'
  dialog.value = true
  nextTick(() => formRef.value?.clearValidate())
}

async function saveProblem() {
  if (!(await formRef.value.validate().catch(() => false))) return
  if (form.templates.some((item) => !item.code.trim())) {
    ElMessage.error('请填写所有语言的示例代码')
    return
  }
  if (JUDGE_LANGUAGES.some(({ value }) => !form.referenceSolutions[value]?.trim())) {
    ElMessage.error('请填写所有语言的参考答案代码')
    return
  }
  const payload = {
    ...form,
    templates: form.templates.map((item) => ({ language: item.language.trim(), code: item.code })),
    referenceSolutions: { ...form.referenceSolutions },
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateProblem(editingId.value, payload)
    } else {
      await createProblem(payload)
    }
    ElMessage.success(editingId.value ? '已保存' : '已发布')
    dialog.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function removeProblem(row) {
  try {
    await ElMessageBox.confirm(`确定删除《${row.title}》？`, '删除题目', { type: 'warning' })
  } catch {
    return
  }
  await deleteProblem(row.id)
  ElMessage.success('已删除')
  await load()
}

async function openCases(row) {
  caseProblem.value = row
  caseDialog.value = true
  await loadCases()
}

async function loadCases() {
  caseLoading.value = true
  try {
    cases.value = await listTestCases(caseProblem.value.id)
  } finally {
    caseLoading.value = false
  }
}

function openCaseForm(row) {
  Object.assign(caseForm, row ? { id: row.id, input: row.input, output: row.output } : { id: null, input: '', output: '' })
  caseFormDialog.value = true
}

async function saveCase() {
  caseSaving.value = true
  try {
    const payload = { input: caseForm.input, output: caseForm.output }
    if (caseForm.id) {
      await updateTestCase(caseProblem.value.id, caseForm.id, payload)
    } else {
      await addTestCase(caseProblem.value.id, payload)
    }
    ElMessage.success('已保存')
    caseFormDialog.value = false
    await loadCases()
  } finally {
    caseSaving.value = false
  }
}

async function removeCase(row) {
  try {
    await ElMessageBox.confirm(`确定删除用例 #${row.id}？`, '删除用例', { type: 'warning' })
  } catch {
    return
  }
  await deleteTestCase(caseProblem.value.id, row.id)
  ElMessage.success('已删除')
  await loadCases()
}

async function importCases() {
  if (!importText.value.trim()) {
    ElMessage.error('请粘贴用例内容')
    return
  }
  importing.value = true
  try {
    const count = await importTestCases(caseProblem.value.id, importText.value)
    ElMessage.success(`已导入 ${count} 条用例`)
    importDialog.value = false
    importText.value = ''
    await loadCases()
  } finally {
    importing.value = false
  }
}

onMounted(async () => {
  tags.value = await listTags()
  await load()
})
</script>

<style scoped>
.bar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}
.search {
  width: 240px;
}
.spacer {
  flex: 1;
}
.tag {
  margin-right: 4px;
}
.muted {
  color: var(--el-text-color-secondary);
}
.unit {
  margin-left: 6px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.pager {
  margin-top: 12px;
}
.full {
  width: 100%;
}
.problem-dialog :deep(.el-dialog__body) {
  max-height: 70vh;
  overflow-y: auto;
}
.templates {
  width: 100%;
}
.template {
  padding: 10px;
  margin-bottom: 10px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 4px;
}
.template-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.lang {
  width: 220px;
}
.case-bar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}
.cell {
  margin: 0;
  max-height: 100px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
  font-size: 12px;
}
.hint {
  margin: 0 0 10px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
</style>
