<template>
  <section v-if="comparisons.length" class="output-comparison" aria-label="答案错误测试点的输出对比">
    <header class="comparison-heading">
      <div>
        <strong>输出对比</strong>
        <span>答案错误的测试点会显示输入、程序实际输出与题目预期输出</span>
      </div>
      <span class="comparison-count">{{ comparisons.length }} 个测试点</span>
    </header>

    <article
      v-for="row in comparisons"
      :key="row.caseNo"
      class="comparison-case"
      :data-case-no="row.caseNo"
      :aria-label="`测试点 ${row.caseNo} 输出对比`"
    >
      <header class="case-heading">
        <strong>测试点 #{{ row.caseNo }}</strong>
        <span>答案错误</span>
      </header>
      <div class="input-block">
        <span class="output-label">测试点输入</span>
        <pre :class="{ 'is-empty': isEmpty(row.input) }" data-input>{{ inputText(row.input) }}</pre>
      </div>
      <div class="output-grid">
        <div class="output-block actual-output">
          <span class="output-label">实际输出</span>
          <pre :class="{ 'is-empty': isEmpty(row.actualOutput) }" data-output="actual">{{ outputText(row.actualOutput) }}</pre>
        </div>
        <div class="output-block expected-output">
          <span class="output-label">预期输出</span>
          <pre :class="{ 'is-empty': isEmpty(row.expectedOutput) }" data-output="expected">{{ outputText(row.expectedOutput) }}</pre>
        </div>
      </div>
    </article>
  </section>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  cases: { type: Array, default: () => [] },
})

const comparisons = computed(() => props.cases.filter((row) =>
  row?.status === 'WA' && (row.input != null || row.actualOutput != null || row.expectedOutput != null)))

function inputText(value) {
  if (value == null) return '未记录'
  return value === '' ? '（空输入）' : value
}

function outputText(value) {
  if (value == null) return '未记录'
  return value === '' ? '（无输出）' : value
}

function isEmpty(value) {
  return value == null || value === ''
}
</script>

<style scoped>
.output-comparison {
  margin-top: 12px;
  overflow: hidden;
  border: 1px solid var(--cl-border, #e4e8ed);
  border-radius: 7px;
  color: #343c48;
  background: #fff;
}

.comparison-heading {
  display: flex;
  min-height: 42px;
  padding: 8px 12px;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-bottom: 1px solid var(--cl-border, #e4e8ed);
  background: #fafbfc;
}

.comparison-heading > div {
  display: flex;
  min-width: 0;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 4px 10px;
}

.comparison-heading strong {
  font-size: 11px;
}

.comparison-heading span {
  color: #778190;
  font-size: 10px;
}

.comparison-heading .comparison-count {
  flex: 0 0 auto;
  color: #9f3434;
  font-weight: 650;
}

.comparison-case + .comparison-case {
  border-top: 1px solid var(--cl-border, #e4e8ed);
}

.case-heading {
  display: flex;
  min-height: 32px;
  padding: 0 12px;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.case-heading strong {
  color: #3c4552;
  font-size: 10px;
}

.case-heading span {
  color: #bd3b3b;
  font-size: 9px;
  font-weight: 700;
}

.input-block {
  padding: 9px 12px 10px;
  border-top: 1px solid #f0f2f4;
}

.output-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  border-top: 1px solid #f0f2f4;
}

.output-block {
  min-width: 0;
  padding: 9px 12px 10px;
}

.output-block + .output-block {
  border-left: 1px solid #f0f2f4;
}

.output-label {
  display: block;
  margin-bottom: 6px;
  color: #697482;
  font-size: 9px;
  font-weight: 750;
  letter-spacing: 0.04em;
}

.actual-output .output-label {
  color: #9a4a23;
}

.expected-output .output-label {
  color: #147153;
}

.input-block pre,
.output-block pre {
  min-height: 42px;
  max-height: 260px;
  margin: 0;
  padding: 8px 9px;
  overflow: auto;
  border: 1px solid #f0e3d9;
  border-radius: 5px;
  color: #4b3324;
  background: #fffaf6;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  tab-size: 4;
  font: 11px/1.6 var(--cl-font-mono, ui-monospace, SFMono-Regular, Consolas, monospace);
}

.input-block pre {
  max-height: 180px;
  border-color: #e1e6ec;
  color: #354252;
  background: #f7f9fb;
}

.expected-output pre {
  border-color: #d9ebe3;
  color: #29463b;
  background: #f6fbf8;
}

.input-block pre.is-empty,
.output-block pre.is-empty {
  color: #8a929e;
  font-family: inherit;
  font-style: italic;
}

@media (max-width: 600px) {
  .comparison-heading {
    align-items: flex-start;
  }

  .output-grid {
    grid-template-columns: 1fr;
  }

  .output-block + .output-block {
    border-top: 1px solid #f0f2f4;
    border-left: 0;
  }
}
</style>
