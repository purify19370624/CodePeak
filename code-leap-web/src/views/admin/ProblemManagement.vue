<template>
  <div class="problem-management-page">
    <section class="management-card">
    <div class="bar">
      <el-input
        v-model="keyword"
        placeholder="题目标题"
        clearable
        class="search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-select v-model="difficultyFilter" clearable placeholder="难度：全部" class="filter" @change="search">
        <el-option v-for="item in DIFFICULTIES" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select v-model="tagFilter" clearable filterable placeholder="知识点：全部" class="filter tag-filter" @change="search">
        <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.id" />
      </el-select>
      <el-button type="primary" @click="search">搜索</el-button>
      <el-button @click="router.push('/admin/tags')">知识点管理</el-button>
      <span class="spacer" />
      <el-button v-if="selectedProblems.length" @click="clearProblemSelection">
        清空选择（{{ selectedProblems.length }}）
      </el-button>
      <el-button
        type="success"
        :disabled="!selectedProblems.length"
        :loading="batchPublishing"
        @click="batchPublishSelected"
      >
        批量发布<span v-if="selectedProblems.length">（{{ selectedProblems.length }}）</span>
      </el-button>
      <el-button
        type="danger"
        :disabled="!selectedProblems.length"
        :loading="batchDeleting"
        @click="batchDeleteSelected"
      >
        批量删除<span v-if="selectedProblems.length">（{{ selectedProblems.length }}）</span>
      </el-button>
      <el-button @click="openProblemImport">批量导入</el-button>
      <el-button type="primary" @click="openCreate">新建题目</el-button>
    </div>

    <div v-if="asyncJobs.length" class="async-job-panel">
      <div v-for="job in asyncJobs" :key="job.jobId" class="async-job-row">
        <div class="async-job-main">
          <strong>{{ job.type === 'IMPORT' ? '批量导入' : '批量发布' }}</strong>
          <el-tag size="small" :type="jobStatusMeta(job.status).type">{{ jobStatusMeta(job.status).label }}</el-tag>
          <span class="async-job-summary">
            成功 {{ job.successCount }} · 跳过 {{ job.skippedCount }} · 失败 {{ job.failedCount }}
          </span>
        </div>
        <el-progress :percentage="job.progressPercent || 0" :stroke-width="8" class="async-job-progress" />
        <span v-if="job.errorMessage" class="async-job-error">{{ job.errorMessage }}</span>
        <div class="async-job-actions">
          <el-button v-if="job.reportAvailable" link type="primary" @click="downloadJobReport(job)">错误报告</el-button>
          <el-button v-if="job.retryable" link type="warning" @click="retryJob(job)">重试失败题目</el-button>
          <el-button v-if="!isTerminalJob(job.status)" link type="danger" @click="cancelJob(job)">取消</el-button>
          <el-button link @click="dismissJob(job.jobId)">移除</el-button>
        </div>
      </div>
    </div>

    <el-table
      ref="problemTableRef"
      v-loading="loading"
      :data="rows"
      row-key="id"
      border
      @selection-change="handleProblemSelectionChange"
    >
      <el-table-column type="selection" width="48" :reserve-selection="true" />
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column label="题号" width="80">
        <template #default="{ row }">{{ row.problemNo > 0 ? row.problemNo : '-' }}</template>
      </el-table-column>
      <el-table-column prop="title" label="标题" min-width="200" />
      <el-table-column label="难度" width="90">
        <template #default="{ row }">
          <el-tag :type="difficultyOf(row.difficulty).type">{{ difficultyOf(row.difficulty).label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="知识点" min-width="180">
        <template #default="{ row }">
          <el-tag v-for="tag in row.tags" :key="tag.id" type="info" class="tag">{{ tag.name }}</el-tag>
          <span v-if="!row.tags.length" class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column label="发布状态" width="110">
        <template #default="{ row }">
          <el-tag :type="row.versionId ? 'success' : 'info'">{{ row.versionId ? '已发布' : '未发布' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="290" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="primary" @click="openCases(row)">测试用例</el-button>
          <el-button link type="success" @click="openVersions(row)">验题发布</el-button>
          <el-button link type="danger" @click="removeProblem(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      layout="total, prev, pager, next, sizes"
      :total="total"
      v-model:page-size="pageSize"
      :current-page="pageNum"
      :page-sizes="[10, 20, 50]"
      @current-change="changePage"
      @size-change="changePageSize"
    />
    </section>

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
          <el-col :span="12">
            <el-form-item label="难度" prop="difficulty">
              <el-select v-model="form.difficulty" class="full">
                <el-option v-for="item in DIFFICULTIES" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="主类别" prop="skillCategory">
              <el-select v-model="form.skillCategory" class="full">
                <el-option v-for="item in SKILL_CATEGORIES" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="知识点">
          <el-select v-model="form.tagIds" multiple filterable class="full" placeholder="可多选">
            <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.id" />
          </el-select>
        </el-form-item>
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
        <el-form-item label="解题提示">
          <el-input
            v-model="form.hintsText"
            type="textarea"
            :rows="4"
            placeholder="每行一条，最多 5 条；用户在刷题页可随时查看，不按提交次数解锁"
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

    <el-dialog v-model="versionDialog" :title="`验题与发布${versionProblem ? '：' + versionProblem.title : ''}`" width="920px">
      <div class="version-toolbar">
        <div>
          <strong>已发布版本不会被草稿修改影响</strong>
          <p class="hint">提交审核会固定当前工作副本，并实际运行五种语言参考解验证全部测试点。只有通过后才能发布。</p>
        </div>
        <el-button type="primary" :loading="versionRunning" @click="createVersion">提交审核并验题</el-button>
      </div>
      <el-alert v-if="versionResult" :title="versionResult" :type="versionResultType" :closable="false" show-icon class="version-alert" />
      <el-table v-loading="versionLoading" :data="versions" border empty-text="还没有候选版本">
        <el-table-column prop="versionNo" label="版本" width="70">
          <template #default="{ row }">v{{ row.versionNo }}</template>
        </el-table-column>
        <el-table-column label="发布状态" width="110">
          <template #default="{ row }"><el-tag :type="versionStatusMeta(row.status).type">{{ versionStatusMeta(row.status).label }}</el-tag></template>
        </el-table-column>
        <el-table-column label="验题结果" min-width="230">
          <template #default="{ row }">
            <el-tag :type="validationMeta(row.validationStatus).type">{{ validationMeta(row.validationStatus).label }}</el-tag>
            <div class="validation-list">
              <span v-for="item in row.validations" :key="item.language" :class="item.status.toLowerCase()">
                {{ item.language }} · {{ item.status === 'PASSED' ? '通过' : item.message || '失败' }}
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button v-if="row.status === 'IN_REVIEW' && row.validationStatus === 'PASSED'" link type="success" @click="publishVersion(row)">发布</el-button>
          </template>
        </el-table-column>
      </el-table>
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

    <el-dialog
      v-model="problemImportDialog"
      title="批量导入题目"
      width="640px"
      :close-on-click-modal="false"
    >
      <el-alert title="填写说明" type="info" :closable="false" show-icon class="import-alert">
        先下载空白模板，任选一种方式填写：在“批量填写”工作表每行填写一道题，或在“填写模板”工作表填写一道题。导入成功后题目保存为草稿，仍需验题发布。
      </el-alert>
      <div class="import-block">
        <div class="import-title">1. 下载空白模板</div>
        <el-button :loading="templateDownloading" @click="downloadImportTemplate">下载 Excel 模板</el-button>
      </div>
      <div class="import-block">
        <div class="import-title">2. 上传填写后的表格</div>
        <el-upload
          v-model:file-list="problemImportFileList"
          drag
          accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
          :auto-upload="false"
          :limit="1"
          :on-change="handleProblemImportChange"
          :on-remove="handleProblemImportRemove"
          :on-exceed="handleProblemImportExceed"
        >
          <div class="el-upload__text">将 Excel 文件拖到此处，或 <em>点击选择</em></div>
          <template #tip>
            <div class="el-upload__tip">仅支持 .xlsx，大小不超过 20MB；一次最多导入 200 道题。</div>
          </template>
        </el-upload>
      </div>
      <template #footer>
        <el-button @click="problemImportDialog = false">取消</el-button>
        <el-button
          type="primary"
          :loading="problemImporting"
          :disabled="!problemImportFile"
          @click="submitProblemImport"
        >
          开始导入
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { h, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  addTestCase,
  batchDeleteProblems,
  cancelProblemJob,
  createProblemImportJob,
  createProblemPublishJob,
  createProblemVersion,
  createProblem,
  deleteProblem,
  deleteTestCase,
  downloadProblemImportTemplate,
  downloadProblemJobReport,
  getAdminProblem,
  getProblemJob,
  importTestCases,
  listProblemJobs,
  listProblemJobItems,
  listAdminProblems,
  listProblemVersions,
  listTags,
  listTestCases,
  publishProblemVersion,
  retryProblemJob,
  updateProblem,
  updateTestCase,
} from '../../api/problem'
import { getAdminAnswer } from '../../api/answer'
import {
  DIFFICULTIES,
  COMPLEXITIES,
  JUDGE_LANGUAGES,
  DEFAULT_CODE_TEMPLATES,
  difficultyOf,
  languageLabel,
} from '../../utils/problem'
import { useScrollPreserver } from '../../utils/scroll'

const router = useRouter()

const rows = ref([])
const tags = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const difficultyFilter = ref(null)
const tagFilter = ref(null)
const loading = ref(false)
const problemTableRef = ref()
const selectedProblems = ref([])
const batchPublishing = ref(false)
const batchDeleting = ref(false)
const { preserveScroll } = useScrollPreserver()
const SKILL_CATEGORIES = [
  { value: 'DATA_STRUCTURE', label: '数据结构' },
  { value: 'ALGORITHM', label: '算法' },
  { value: 'DESIGN', label: '设计' },
  { value: 'ENGINEERING', label: '基础架构' },
]

const dialog = ref(false)
const editingId = ref(null)
const answerLanguage = ref('cpp')
const saving = ref(false)
const formRef = ref()
const form = reactive(blankForm())
const rules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  difficulty: [{ required: true, message: '请选择难度', trigger: 'change' }],
  skillCategory: [{ required: true, message: '请选择主类别', trigger: 'change' }],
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

const problemImportDialog = ref(false)
const problemImportFileList = ref([])
const problemImportFile = ref(null)
const templateDownloading = ref(false)
const problemImporting = ref(false)
const asyncJobs = reactive([])
let jobPollTimer = null
const jobDismissTimers = new Map()

const versionDialog = ref(false)
const versionProblem = ref(null)
const versions = ref([])
const versionLoading = ref(false)
const versionRunning = ref(false)
const versionResult = ref('')
const versionResultType = ref('success')

function blankForm() {
  return {
    title: '',
    difficulty: 1,
    type: 'PROGRAMMING',
    skillCategory: 'ALGORITHM',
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
    hintsText: '',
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
    const page = await listAdminProblems({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: keyword.value || undefined,
      difficulty: difficultyFilter.value ?? undefined,
      tagId: tagFilter.value ?? undefined,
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

async function changePage(page) {
  pageNum.value = page
  await preserveScroll(load)
}

async function changePageSize() {
  pageNum.value = 1
  await load()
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
    getAdminProblem(row.id),
    getAdminAnswer(row.id).catch(() => null),
  ])
  editingId.value = detail.id
  Object.assign(form, {
    title: detail.title,
    difficulty: detail.difficulty,
    type: detail.type,
    skillCategory: detail.skillCategory ?? 'ALGORITHM',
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
    hintsText: (detail.hints || []).join('\n'),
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
    hints: form.hintsText.split(/\r?\n/).map((item) => item.trim()).filter(Boolean),
    templates: form.templates.map((item) => ({ language: item.language.trim(), code: item.code })),
    referenceSolutions: { ...form.referenceSolutions },
  }
  delete payload.hintsText
  saving.value = true
  try {
    if (editingId.value) {
      await updateProblem(editingId.value, payload)
    } else {
      await createProblem(payload)
    }
    ElMessage.success(editingId.value ? '草稿已保存，发布后才会更新题库' : '草稿已创建')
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
  clearProblemSelection()
  await load()
}

function handleProblemSelectionChange(selection) {
  selectedProblems.value = selection
}

function clearProblemSelection() {
  problemTableRef.value?.clearSelection()
  selectedProblems.value = []
}

async function batchPublishSelected() {
  const ids = selectedProblems.value.map((row) => row.id)
  if (!ids.length) return
  if (ids.length > 50) {
    ElMessage.warning('一次最多发布 50 道题，请减少跨页选择后重试')
    return
  }
  try {
    await ElMessageBox.confirm(
      `将异步处理所选的 ${ids.length} 道题目。系统会自动验题，验题通过的题目再发布。`,
      '批量发布',
      { type: 'info', confirmButtonText: '创建发布任务', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  batchPublishing.value = true
  try {
    const created = await createProblemPublishJob(ids, newIdempotencyKey())
    clearProblemSelection()
    trackJob(created, 'PUBLISH')
    ElMessage.success('发布任务已创建，可以继续其他操作')
  } catch (error) {
    const message = error?.response?.data?.message || error?.message || '创建发布任务失败'
    ElMessage.error(message)
  } finally {
    batchPublishing.value = false
  }
}
async function batchDeleteSelected() {
  const rows = selectedProblems.value
  if (!rows.length) return
  if (rows.length > 100) {
    ElMessage.warning('一次最多删除 100 道题，请减少跨页选择后重试')
    return
  }
  const publishedCount = rows.filter((row) => row.versionId).length
  const warning = publishedCount > 0
    ? `其中 ${publishedCount} 道已发布，删除后会从用户端下架；历史提交记录会保留。`
    : '历史提交记录会保留。'
  try {
    await ElMessageBox.confirm(
      `确定删除所选的 ${rows.length} 道题目？${warning}`,
      '批量删除题目',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return
  }
  batchDeleting.value = true
  try {
    const result = await batchDeleteProblems(rows.map((row) => row.id))
    clearProblemSelection()
    await load()
    const failed = result.results.filter((item) => !item.success)
    if (!failed.length) {
      ElMessage.success(`已删除 ${result.deletedCount} 道题目`)
      return
    }
    const detail = failed
      .map((item) => `${item.title || `题目 #${item.problemId}`}：${item.message}`)
      .join('\n')
    await ElMessageBox.alert(
      h(
        'div',
        { style: 'white-space: pre-line; max-height: 360px; overflow: auto; line-height: 1.6;' },
        `成功删除 ${result.deletedCount} 道，失败 ${result.failedCount} 道。\n\n${detail}`,
      ),
      '批量删除结果',
      { type: result.deletedCount > 0 ? 'warning' : 'error', confirmButtonText: '知道了' },
    ).catch(() => {})
  } catch (error) {
    const message = error?.response?.data?.message || error?.message || '批量删除失败'
    await ElMessageBox.alert(
      h('div', { style: 'white-space: pre-line; max-height: 360px; overflow: auto; line-height: 1.6;' }, message),
      '批量删除失败',
      { type: 'error', confirmButtonText: '知道了' },
    ).catch(() => {})
  } finally {
    batchDeleting.value = false
  }
}

function openProblemImport() {
  problemImportFileList.value = []
  problemImportFile.value = null
  problemImportDialog.value = true
}

async function downloadImportTemplate() {
  templateDownloading.value = true
  try {
    const blob = await downloadProblemImportTemplate()
    const url = URL.createObjectURL(blob)
    try {
      const link = document.createElement('a')
      link.href = url
      link.download = '题目批量导入模板.xlsx'
      document.body.appendChild(link)
      link.click()
      link.remove()
    } finally {
      URL.revokeObjectURL(url)
    }
  } finally {
    templateDownloading.value = false
  }
}

function handleProblemImportChange(uploadFile) {
  const raw = uploadFile.raw
  if (!raw) {
    problemImportFile.value = null
    return
  }
  if (!raw.name.toLowerCase().endsWith('.xlsx')) {
    ElMessage.error('请选择 .xlsx 格式的 Excel 文件')
    problemImportFileList.value = []
    problemImportFile.value = null
    return
  }
  if (raw.size > 20 * 1024 * 1024) {
    ElMessage.error('导入文件不能超过 20MB')
    problemImportFileList.value = []
    problemImportFile.value = null
    return
  }
  problemImportFile.value = raw
}

function handleProblemImportRemove() {
  problemImportFile.value = null
}

function handleProblemImportExceed() {
  ElMessage.warning('一次只能选择一个 Excel 文件，请先移除已选文件')
}

async function submitProblemImport() {
  if (!problemImportFile.value) return
  problemImporting.value = true
  try {
    const created = await createProblemImportJob(problemImportFile.value, newIdempotencyKey())
    trackJob(created, 'IMPORT')
    ElMessage.success('导入任务已创建，可以继续其他操作')
    problemImportDialog.value = false
    problemImportFileList.value = []
    problemImportFile.value = null
  } catch (error) {
    const message = error?.response?.data?.message || error?.message || '创建导入任务失败'
    ElMessage.error(message)
  } finally {
    problemImporting.value = false
  }
}
async function openVersions(row) {
  versionProblem.value = row
  versionDialog.value = true
  versionResult.value = ''
  await loadVersions()
}

async function loadVersions() {
  versionLoading.value = true
  try {
    versions.value = await listProblemVersions(versionProblem.value.id)
  } finally {
    versionLoading.value = false
  }
}

async function createVersion() {
  versionRunning.value = true
  versionResult.value = ''
  try {
    const result = await createProblemVersion(versionProblem.value.id)
    const passed = result.validationStatus === 'PASSED'
    versionResultType.value = passed ? 'success' : 'error'
    versionResult.value = passed
      ? `版本 v${result.versionNo} 已通过五语言验题，可以发布。`
      : `版本 v${result.versionNo} 未通过验题：${result.validationMessage}`
    await loadVersions()
  } finally {
    versionRunning.value = false
  }
}

async function publishVersion(row) {
  try {
    await ElMessageBox.confirm(
      `发布 v${row.versionNo} 后，新提交会固定使用这个版本，旧提交仍保留原版本。`,
      '发布题目版本',
      { type: 'info', confirmButtonText: '确认发布', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  versionRunning.value = true
  try {
    await publishProblemVersion(versionProblem.value.id, row.id)
    versionResultType.value = 'success'
    versionResult.value = `v${row.versionNo} 已发布到题库`
    await Promise.all([loadVersions(), load()])
  } finally {
    versionRunning.value = false
  }
}

function versionStatusMeta(status) {
  if (status === 'PUBLISHED') return { label: '已发布', type: 'success' }
  if (status === 'IN_REVIEW') return { label: '已通过待发布', type: 'warning' }
  if (status === 'CHANGES_REQUESTED') return { label: '需修改', type: 'danger' }
  return { label: '历史版本', type: 'info' }
}

function validationMeta(status) {
  if (status === 'PASSED') return { label: '全部通过', type: 'success' }
  if (status === 'FAILED') return { label: '验题失败', type: 'danger' }
  if (status === 'LEGACY') return { label: '历史快照', type: 'info' }
  return { label: '等待验题', type: 'info' }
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

function newIdempotencyKey() {
  return globalThis.crypto?.randomUUID?.() || `${Date.now()}-${Math.random().toString(36).slice(2)}`
}

function isTerminalJob(status) {
  return ['SUCCEEDED', 'PARTIAL_SUCCEEDED', 'FAILED', 'CANCELED'].includes(status)
}

function jobStatusMeta(status) {
  const values = {
    QUEUED: ['排队中', 'info'],
    RUNNING: ['处理中', 'primary'],
    SUCCEEDED: ['已完成', 'success'],
    PARTIAL_SUCCEEDED: ['部分成功', 'warning'],
    FAILED: ['失败', 'danger'],
    CANCEL_REQUESTED: ['正在取消', 'warning'],
    CANCELED: ['已取消', 'info'],
  }
  const [label, type] = values[status] || [status, 'info']
  return { label, type }
}

function trackJob(created, type) {
  clearJobDismissTimer(created.jobId)
  const current = asyncJobs.find((job) => job.jobId === created.jobId)
  if (current) {
    Object.assign(current, { status: created.status, notified: false })
  } else {
    asyncJobs.unshift({
      jobId: created.jobId,
      type,
      status: created.status,
      totalCount: 0,
      successCount: 0,
      skippedCount: 0,
      failedCount: 0,
      progressPercent: 0,
      reportAvailable: false,
      retryable: false,
      notified: false,
    })
    if (asyncJobs.length > 5) asyncJobs.splice(5)
  }
  pollJobs()
  if (!jobPollTimer) jobPollTimer = window.setInterval(pollJobs, 1500)
}

let pollingJobs = false
async function pollJobs() {
  if (pollingJobs) return
  pollingJobs = true
  try {
    const active = asyncJobs.filter((job) => !isTerminalJob(job.status))
    await Promise.all(active.map(async (job) => {
      try {
        const fresh = await getProblemJob(job.jobId)
        Object.assign(job, fresh)
        if (isTerminalJob(fresh.status) && !job.notified) {
          job.notified = true
          scheduleJobDismiss(job.jobId)
          await notifyJobFinished(job)
        }
      } catch (error) {
        job.errorMessage = error?.response?.data?.message || error?.message || '任务状态刷新失败'
      }
    }))
    if (!asyncJobs.some((job) => !isTerminalJob(job.status)) && jobPollTimer) {
      window.clearInterval(jobPollTimer)
      jobPollTimer = null
    }
  } finally {
    pollingJobs = false
  }
}

async function notifyJobFinished(job) {
  const type = job.type === 'IMPORT' ? '批量导入' : '批量发布'
  if (job.status === 'SUCCEEDED') {
    ElMessage.success(`${type}完成：成功 ${job.successCount}，跳过 ${job.skippedCount}`)
    if (job.type === 'IMPORT') {
      pageNum.value = 1
      keyword.value = ''
    }
    await load()
    return
  }
  if (job.status === 'CANCELED') {
    ElMessage.info(`${type}已取消`)
    if (job.type === 'PUBLISH') await load()
    return
  }
  let details = ''
  if (job.type === 'PUBLISH' && job.failedCount > 0) {
    try {
      const page = await listProblemJobItems(job.jobId, { pageNum: 1, pageSize: 100 })
      details = (page.records || [])
        .filter((item) => ['VALIDATION_FAILED', 'CONFLICT', 'FAILED'].includes(item.status))
        .map((item) => `题目 #${item.problemId}：${item.errorMessage || item.errorCode || '处理失败'}`)
        .join('\n')
    } catch {
      details = ''
    }
  }
  const summary = `${type}${job.status === 'CANCELED' ? '已取消' : '已结束'}：成功 ${job.successCount}，跳过 ${job.skippedCount}，失败 ${job.failedCount}。${job.errorMessage || ''}${details ? `\n\n${details}` : ''}`
  if (job.type === 'PUBLISH') await load()
  await ElMessageBox.alert(summary, `${type}结果`, {
    type: job.status === 'PARTIAL_SUCCEEDED' ? 'warning' : 'error',
    confirmButtonText: '知道了',
  }).catch(() => {})
}

async function retryJob(job) {
  try {
    const updated = await retryProblemJob(job.jobId)
    Object.assign(job, updated, { notified: false })
    trackJob({ jobId: job.jobId, status: updated.status }, job.type)
  } catch (error) {
    ElMessage.error(error?.response?.data?.message || error?.message || '重试任务失败')
  }
}

async function cancelJob(job) {
  try {
    const updated = await cancelProblemJob(job.jobId)
    const terminal = isTerminalJob(updated.status)
    Object.assign(job, updated, { notified: terminal })
    ElMessage.info('已提交取消请求，正在执行的题目会完成提交')
    if (terminal) {
      scheduleJobDismiss(job.jobId)
    } else {
      pollJobs()
      if (!jobPollTimer) jobPollTimer = window.setInterval(pollJobs, 1500)
    }
  } catch (error) {
    ElMessage.error(error?.response?.data?.message || error?.message || '取消任务失败')
  }
}

async function downloadJobReport(job) {
  try {
    const blob = await downloadProblemJobReport(job.jobId)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `题目任务错误报告-${job.jobId}.txt`
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
  } catch (error) {
    ElMessage.error(error?.response?.data?.message || error?.message || '下载错误报告失败')
  }
}

function dismissJob(jobId) {
  clearJobDismissTimer(jobId)
  const index = asyncJobs.findIndex((job) => job.jobId === jobId)
  if (index >= 0) asyncJobs.splice(index, 1)
  if (!asyncJobs.length && jobPollTimer) {
    window.clearInterval(jobPollTimer)
    jobPollTimer = null
  }
}

function scheduleJobDismiss(jobId, delay = 3000) {
  clearJobDismissTimer(jobId)
  const timer = window.setTimeout(() => {
    jobDismissTimers.delete(jobId)
    dismissJob(jobId)
  }, delay)
  jobDismissTimers.set(jobId, timer)
}

function clearJobDismissTimer(jobId) {
  const timer = jobDismissTimers.get(jobId)
  if (timer) {
    window.clearTimeout(timer)
    jobDismissTimers.delete(jobId)
  }
}

async function loadRecentJobs() {
  try {
    const jobs = await listProblemJobs(5, true)
    for (const job of jobs) {
      if (asyncJobs.some((item) => item.jobId === job.jobId)) continue
      const terminal = isTerminalJob(job.status)
      asyncJobs.push({ ...job, notified: terminal })
      if (terminal) scheduleJobDismiss(job.jobId)
    }
    if (asyncJobs.some((job) => !isTerminalJob(job.status)) && !jobPollTimer) {
      jobPollTimer = window.setInterval(pollJobs, 1500)
    }
  } catch {
    // 任务历史加载失败不影响题目管理主流程，新建任务后仍会显示进度。
  }
}

onMounted(async () => {
  loadRecentJobs()
  tags.value = await listTags()
  await load()
})
onUnmounted(() => {
  if (jobPollTimer) window.clearInterval(jobPollTimer)
  for (const timer of jobDismissTimers.values()) window.clearTimeout(timer)
  jobDismissTimers.clear()
})
</script>

<style scoped>
.problem-management-page { min-width: 0; }
.management-card {
  padding: 18px;
  border: 1px solid #e8edf7;
  border-radius: 16px;
  background: #fff;
  box-shadow: 0 10px 32px rgba(45, 79, 145, 0.07);
}
.bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 16px;
  padding: 12px;
  border: 1px solid #edf1f8;
  border-radius: 12px;
  background: #f8faff;
}
.async-job-panel { margin-bottom: 14px; border: 1px solid var(--el-border-color-light); border-radius: 8px; background: var(--el-bg-color); overflow: hidden; }
.async-job-row { display: grid; grid-template-columns: minmax(260px, 1fr) minmax(160px, 240px) auto; align-items: center; gap: 12px; padding: 12px 14px; border-bottom: 1px solid var(--el-border-color-lighter); }
.async-job-row:last-child { border-bottom: 0; }
.async-job-main { display: flex; align-items: center; gap: 8px; min-width: 0; }
.async-job-summary { color: var(--el-text-color-secondary); font-size: 13px; }
.async-job-progress { min-width: 130px; }
.async-job-error { grid-column: 1 / 3; grid-row: 2; color: var(--el-color-danger); font-size: 12px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.async-job-actions { grid-column: 3; grid-row: 1; display: flex; justify-content: flex-end; }
.search {
  width: 250px;
}
.filter {
  width: 150px;
}
.tag-filter { width: 170px; }
.management-card :deep(.el-table th.el-table__cell) {
  background: #f3f6ff;
  color: #3f4a60;
  font-weight: 650;
}
.management-card :deep(.el-table) {
  border-radius: 10px;
  overflow: hidden;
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
  display: flex;
  margin-top: 18px;
  justify-content: flex-end;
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
.version-toolbar { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; margin-bottom: 14px; }
.version-toolbar p { margin: 5px 0 0; }
.version-alert { margin-bottom: 12px; }
.validation-list { display: grid; gap: 3px; margin-top: 6px; color: var(--el-text-color-secondary); font-size: 12px; }
.validation-list .failed { color: var(--el-color-danger); }
.validation-list .passed { color: var(--el-color-success); }
.import-alert { margin-bottom: 16px; line-height: 1.6; }
.import-block { margin-bottom: 18px; }
.import-title { margin-bottom: 8px; font-weight: 600; color: var(--el-text-color-primary); }
</style>
