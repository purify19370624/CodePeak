<template>
  <div ref="host" class="code-editor" />
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { basicSetup } from 'codemirror'
import { Compartment, EditorState } from '@codemirror/state'
import { EditorView } from '@codemirror/view'

const props = defineProps({
  modelValue: { type: String, default: '' },
  language: { type: String, default: 'cpp' },
})
const emit = defineEmits(['update:modelValue', 'change'])

const host = ref(null)
const languageSlot = new Compartment()
let view = null
let languageRequest = 0

async function loadLanguage(name) {
  if (name === 'java') return (await import('@codemirror/lang-java')).java()
  if (name === 'python') return (await import('@codemirror/lang-python')).python()
  if (name === 'rust') return (await import('@codemirror/lang-rust')).rust()
  if (name === 'javascript') return (await import('@codemirror/lang-javascript')).javascript()
  return (await import('@codemirror/lang-cpp')).cpp()
}

async function applyLanguage(name) {
  const request = ++languageRequest
  const extension = await loadLanguage(name)
  if (!view || request !== languageRequest) return
  view.dispatch({ effects: languageSlot.reconfigure(extension) })
}

onMounted(() => {
  view = new EditorView({
    parent: host.value,
    state: EditorState.create({
      doc: props.modelValue,
      extensions: [
        basicSetup,
        languageSlot.of([]),
        EditorView.contentAttributes.of({ 'aria-label': '代码编辑器', spellcheck: 'false' }),
        EditorView.updateListener.of((update) => {
          if (!update.docChanged) return
          const value = update.state.doc.toString()
          emit('update:modelValue', value)
          emit('change', value)
        }),
      ],
    }),
  })
  applyLanguage(props.language)
})

watch(() => props.modelValue, (value) => {
  if (!view || value === view.state.doc.toString()) return
  view.dispatch({
    changes: { from: 0, to: view.state.doc.length, insert: value ?? '' },
  })
})

watch(() => props.language, (language) => {
  if (!view) return
  applyLanguage(language)
})

onBeforeUnmount(() => {
  view?.destroy()
  view = null
})
</script>

<style scoped>
.code-editor {
  height: 100%;
  min-height: 280px;
  overflow: hidden;
  border: 1px solid var(--cl-border);
  border-radius: 7px;
  background: #fff;
}
.code-editor:focus-within {
  border-color: #c7ccd3;
}
.code-editor :deep(.cm-editor) {
  height: 100%;
  color: #27303c;
  background: #fff;
  font-size: 13px;
}
.code-editor :deep(.cm-editor.cm-focused) {
  outline: none;
}
.code-editor :deep(.cm-scroller) {
  font-family: var(--cl-font-mono);
  line-height: 1.65;
}
.code-editor :deep(.cm-content) {
  padding: 10px 0;
  caret-color: var(--cl-accent);
}
.code-editor :deep(.cm-line) {
  padding: 0 10px 0 7px;
}
.code-editor :deep(.cm-gutters) {
  min-width: 46px;
  border-right: 1px solid #edf0f3;
  color: #9aa3af;
  background: #fafbfc;
}
.code-editor :deep(.cm-lineNumbers .cm-gutterElement) {
  padding: 0 11px 0 7px;
  font-size: 11px;
}
.code-editor :deep(.cm-activeLine) {
  background: #f9fafb;
}
.code-editor :deep(.cm-activeLineGutter) {
  color: #566171;
  background: #f1f3f5;
}
.code-editor :deep(.cm-selectionBackground),
.code-editor :deep(.cm-focused .cm-selectionBackground) {
  background: #ffe1c4 !important;
}
</style>
