<template>
  <div v-loading="loading" class="detail">
    <template v-if="problem">
      <div class="head">
        <h2>{{ problem.title }}</h2>
        <div class="meta">
          <el-tag :type="difficultyOf(problem.difficulty).type">{{ difficultyOf(problem.difficulty).label }}</el-tag>
          <el-tag type="info">{{ typeLabel(problem.type) }}</el-tag>
          <el-tag v-for="tag in problem.tags" :key="tag.id">{{ tag.name }}</el-tag>
          <span class="limit">
            时间复杂度 {{ problem.timeComplexity || '未标注' }} · 空间复杂度 {{ problem.spaceComplexity || '未标注' }}
          </span>
        </div>
      </div>

      <el-card class="block" shadow="never">
        <h3>题目描述</h3>
        <div class="text">{{ problem.description || '暂无描述' }}</div>
      </el-card>

      <el-row :gutter="16">
        <el-col :span="12">
          <el-card shadow="never">
            <h3>输入说明</h3>
            <div class="text">{{ problem.inputDesc || '无' }}</div>
          </el-card>
        </el-col>
        <el-col :span="12">
          <el-card shadow="never">
            <h3>输出说明</h3>
            <div class="text">{{ problem.outputDesc || '无' }}</div>
          </el-card>
        </el-col>
      </el-row>

      <el-card class="block" shadow="never">
        <h3>样例</h3>
        <el-row :gutter="16">
          <el-col :span="12">
            <h4>样例输入</h4>
            <pre class="sample">{{ problem.sampleInput || '（空）' }}</pre>
          </el-col>
          <el-col :span="12">
            <h4>样例输出</h4>
            <pre class="sample">{{ problem.sampleOutput || '（空）' }}</pre>
          </el-col>
        </el-row>
      </el-card>

      <el-card v-if="problem.type === 'PROGRAMMING'" shadow="never">
        <template #header>
          <div class="editor-head">
            <span>代码编辑器</span>
            <el-select v-model="language" class="lang" @change="applyTemplate">
              <el-option v-for="item in languages" :key="item" :label="item" :value="item" />
            </el-select>
          </div>
        </template>
        <el-input v-model="code" type="textarea" :rows="18" class="code" spellcheck="false" />
        <div class="actions">
          <el-button type="primary" @click="submit">提交</el-button>
          <span class="hint">判题模块尚未接入，当前提交只做本地提示</span>
        </div>
      </el-card>
      <el-alert v-else :closable="false" type="info" title="该题型暂不支持在线作答" />
    </template>
    <el-empty v-else-if="!loading" description="题目不存在" />
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getProblem } from '../../api/problem'
import { difficultyOf, typeLabel } from '../../utils/problem'

const route = useRoute()
const loading = ref(true)
const problem = ref(null)
const language = ref('')
const code = ref('')

const languages = computed(() =>
  problem.value?.templates?.length ? problem.value.templates.map((item) => item.language) : ['cpp'],
)

function applyTemplate() {
  code.value = problem.value?.templates?.find((item) => item.language === language.value)?.code ?? ''
}

function submit() {
  ElMessage.info('判题模块尚未接入，代码不会被提交')
}

onMounted(async () => {
  try {
    problem.value = await getProblem(route.params.id)
    language.value = languages.value[0]
    applyTemplate()
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.detail {
  min-height: 200px;
}
.head {
  margin-bottom: 16px;
}
.meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.limit {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.block,
.el-row {
  margin-bottom: 16px;
}
h3 {
  margin: 0 0 8px;
  font-size: 15px;
}
h4 {
  margin: 0 0 6px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.text {
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.7;
}
.sample {
  margin: 0;
  padding: 10px;
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  background: var(--el-fill-color-light);
  border-radius: 4px;
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
}
.editor-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.lang {
  width: 140px;
}
.code :deep(textarea) {
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
  font-size: 13px;
}
.actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
}
.hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
