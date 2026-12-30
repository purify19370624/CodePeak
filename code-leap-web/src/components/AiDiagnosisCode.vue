<template>
  <div ref="host" class="diagnosis-editor" aria-label="带错误高亮的只读提交代码" />
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  code: { type: String, default: '' },
  language: { type: String, default: '' },
  evidence: { type: Array, default: () => [] },
})

const host = ref(null)
let editor
let monacoApi
let decorations
let alive = true

const languageIds = {
  cpp: 'cpp', c: 'cpp', java: 'java', python: 'python', javascript: 'javascript', rust: 'rust',
}

async function mountEditor() {
  if (!host.value || editor) return
  const [{ default: EditorWorker }, monaco] = await Promise.all([
    import('monaco-editor/editor/editor.worker?worker'),
    import('monaco-editor'),
  ])
  if (!alive || !host.value) return
  self.MonacoEnvironment = { getWorker: () => new EditorWorker() }
  monacoApi = monaco
  editor = monaco.editor.create(host.value, {
    value: props.code || '',
    language: languageIds[props.language] || 'plaintext',
    readOnly: true,
    domReadOnly: true,
    minimap: { enabled: false },
    scrollBeyondLastLine: false,
    glyphMargin: true,
    lineNumbersMinChars: 4,
    automaticLayout: true,
    fontSize: 13,
    tabSize: 4,
    wordWrap: 'off',
  })
  applyEvidence()
}

function applyEvidence() {
  if (!editor || !monacoApi) return
  decorations?.clear()
  const items = (props.evidence || []).filter((item) => item.lineStart >= 1 && item.lineEnd >= item.lineStart).flatMap((item, index) => {
    const start = Math.min(item.lineStart, editor.getModel().getLineCount())
    const end = Math.min(item.lineEnd, editor.getModel().getLineCount())
    return [{
      range: new monacoApi.Range(start, 1, end, 1),
      options: {
        isWholeLine: true,
        className: `ai-evidence-line ai-evidence-tone-${index % 5}`,
        glyphMarginClassName: 'ai-evidence-glyph',
        hoverMessage: { value: item.explanation || '' },
        overviewRuler: { color: '#f59e0b99', position: monacoApi.editor.OverviewRulerLane.Right },
      },
    }]
  })
  decorations = editor.createDecorationsCollection(items)
}

function focusEvidence(index) {
  const item = props.evidence?.[index]
  if (!editor || !item) return
  const line = Math.max(1, Math.min(item.lineStart, editor.getModel().getLineCount()))
  editor.revealLineInCenter(line)
  editor.setSelection(new monacoApi.Range(line, 1, line, 1))
}

defineExpose({ focusEvidence })
watch(() => props.evidence, applyEvidence, { deep: true })
watch(() => props.code, (value) => {
  if (editor && editor.getValue() !== value) editor.setValue(value || '')
  applyEvidence()
})
onMounted(mountEditor)
onBeforeUnmount(() => {
  alive = false
  decorations?.clear()
  editor?.dispose()
})
</script>

<style scoped>
.diagnosis-editor { height: 440px; border: 1px solid var(--el-border-color); border-radius: 6px; overflow: hidden; }
:deep(.ai-evidence-line) { background: rgba(245, 158, 11, .12); }
:deep(.ai-evidence-tone-1) { background: rgba(239, 68, 68, .12); }
:deep(.ai-evidence-tone-2) { background: rgba(59, 130, 246, .12); }
:deep(.ai-evidence-tone-3) { background: rgba(16, 185, 129, .12); }
:deep(.ai-evidence-tone-4) { background: rgba(168, 85, 247, .12); }
:deep(.ai-evidence-glyph) { border-left: 3px solid #f59e0b; }
@media (max-width: 720px) { .diagnosis-editor { height: 360px; } }
</style>
