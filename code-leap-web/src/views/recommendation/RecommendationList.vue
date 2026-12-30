<template>
  <div class="recommendation-page">
    <div v-if="loading && !result && !viewStatus" class="loading-layout" aria-label="正在读取推荐结果">
      <div class="loading-panels">
        <span v-for="item in 2" :key="item" class="skeleton panel-skeleton" />
      </div>
      <span class="skeleton card-skeleton" />
      <div class="loading-cards">
        <span v-for="item in 2" :key="item" class="skeleton small-skeleton" />
      </div>
    </div>

    <el-alert v-else-if="error" :title="error" type="error" :closable="false" show-icon class="request-error">
      <template #default>
        <button type="button" class="text-action" @click="load()">重新加载</button>
      </template>
    </el-alert>

    <section v-else-if="viewStatus === 'PENDING' && !result" class="pending-state" aria-live="polite">
      <div class="pending-visual" aria-hidden="true">
        <span class="pending-ring" />
        <span class="pending-horizon" />
        <strong>10<small>分钟</small></strong>
      </div>
      <div class="pending-copy">
        <span class="section-index">NEXT RECOMMENDATION BATCH</span>
        <h2>推荐正在排队生成</h2>
        <div class="pending-steps" aria-label="推荐生成步骤">
          <span class="is-done"><i>1</i> 学情已登记</span>
          <b aria-hidden="true">→</b>
          <span><i>2</i> 等待定时批次</span>
          <b aria-hidden="true">→</b>
          <span><i>3</i> 读取推荐结果</span>
        </div>
      </div>
      <el-button :loading="loading" @click="load()">立即检查</el-button>
    </section>

    <template v-else-if="result">
      <section class="signal-grid" aria-label="本轮学情判断">
        <article class="signal-panel difficulty-panel">
          <header class="panel-head">
            <div>
              <span>LEVEL SIGNAL</span>
              <h2>当前建议难度</h2>
            </div>
            <small>01</small>
          </header>

          <div class="target-row">
            <strong>{{ difficulty.label }}</strong>
            <div>
              <span>基于近 30 天 {{ result.difficultyProfile.recentSubmissionCount }} 次有效提交</span>
              <p>近期加权通过率 {{ formatNumber(result.difficultyProfile.recentWeightedPassRate) }}%</p>
            </div>
          </div>

          <div class="difficulty-scale" :aria-label="`建议难度：${difficulty.label}`">
            <div
              v-for="level in difficultyLevels"
              :key="level.value"
              class="difficulty-step"
              :class="{ 'is-target': level.value === difficulty.value, 'is-lower': level.value < difficulty.value }"
            >
              <i />
              <span>{{ level.label }}</span>
            </div>
          </div>
          <p class="panel-summary">{{ result.difficultyProfile.summary }}</p>
        </article>

        <article class="signal-panel focus-panel">
          <header class="panel-head">
            <div>
              <span>FOCUS MAP</span>
              <h2>本轮重点知识点</h2>
            </div>
            <small>02</small>
          </header>

          <div v-if="result.focusPoints.length" class="focus-list">
            <div v-for="point in result.focusPoints" :key="point.tagId" class="focus-row">
              <div class="focus-main">
                <div class="focus-name">
                  <strong>{{ point.tagName }}</strong>
                  <span v-if="point.recentAiDiagnoses">AI 归因 · {{ point.dominantErrorTypeLabel || '近期错误' }} ×{{ point.recentAiDiagnoses }}</span>
                </div>
                <div class="focus-stats">
                  <span>通过 {{ point.passedProblems }}/{{ point.practicedProblems }}</span>
                  <b>{{ formatNumber(point.passRate) }}%</b>
                </div>
              </div>
              <div class="mastery-track" aria-hidden="true">
                <i :style="{ width: clampPercent(point.passRate) }" />
              </div>
            </div>
          </div>
          <div v-else class="focus-empty">
            <span class="focus-empty-mark" aria-hidden="true">↗</span>
            <div>
              <strong>{{ result.recommendations.length ? '从第一道题开始建立学情' : '已练习知识点掌握良好' }}</strong>
              <p>{{ result.recommendations.length ? '完成练习后，这里会出现你的薄弱知识点与 AI 错误归因。' : '当前没有通过率低于 80% 的知识点，可以继续挑战新的知识领域。' }}</p>
            </div>
          </div>
        </article>
      </section>

      <section class="formula-strip" aria-label="评分依据">
        <div class="formula-title">
          <span>SCORING MODEL</span>
          <strong>本轮如何排序</strong>
        </div>
        <div v-for="weight in activeWeights" :key="weight.key" class="weight-item">
          <span class="weight-swatch" :class="`swatch-${weight.key}`" />
          <div>
            <small>{{ weight.label }}</small>
            <strong>{{ formatWeight(weight.value) }}</strong>
          </div>
        </div>
        <p v-if="!result.effectiveWeights.errorType">
          题库暂未配置“题目适合训练的错误类型”标签，本轮按知识点与难度评分，错误类型维度不参与得分。
        </p>
      </section>

      <section class="results-section">
        <header class="results-head">
          <div>
            <span class="section-index">RECOMMENDED FOR YOU</span>
            <h2>本轮推荐</h2>
          </div>
          <p v-if="result.recommendations.length">简单 → 中等 → 困难循序安排 · 共 {{ result.recommendations.length }} 题</p>
        </header>

        <div v-if="result.recommendations.length" class="recommendation-grid">
          <article v-for="(item, index) in result.recommendations" :key="item.problemId" class="recommendation-card">
            <header class="card-top">
              <div class="rank-mark">
                <span>推荐</span>
                <strong>{{ String(index + 1).padStart(2, '0') }}</strong>
              </div>
              <div class="card-status">
                <span class="difficulty-pill" :class="`difficulty-${item.difficulty}`">{{ item.difficultyLabel }}</span>
                <div class="score-dial" :aria-label="`综合得分 ${formatNumber(item.recommendationScore)}`">
                  <small>匹配度</small>
                  <strong>{{ formatNumber(item.recommendationScore) }}</strong>
                </div>
              </div>
            </header>

            <div class="card-body">
              <h3>
                <router-link :to="{ name: 'problem-detail', params: { id: item.problemId } }">
                  <span v-if="item.problemNo != null">#{{ item.problemNo }}</span>{{ item.title }}
                </router-link>
              </h3>
              <div class="knowledge-tags" aria-label="题目知识点">
                <span
                  v-for="tag in item.knowledgePoints"
                  :key="tag"
                  :class="{ 'is-matched': item.matchedKnowledgePoints.includes(tag) }"
                >{{ tag }}</span>
              </div>
              <div class="reason-block">
                <span class="reason-mark" aria-hidden="true">WHY</span>
                <p>{{ item.reason }}</p>
              </div>
              <div class="score-breakdown" aria-label="分项得分">
                <div>
                  <span>知识点匹配</span>
                  <i><b :style="{ width: clampPercent(item.knowledgeMatchScore) }" /></i>
                  <strong>{{ formatNumber(item.knowledgeMatchScore) }}</strong>
                </div>
                <div>
                  <span>难度匹配</span>
                  <i><b :style="{ width: clampPercent(item.difficultyMatchScore) }" /></i>
                  <strong>{{ formatNumber(item.difficultyMatchScore) }}</strong>
                </div>
              </div>
            </div>

            <footer class="card-footer">
              <span>第 {{ index + 1 }} 步 · {{ progressionLabel(item.difficulty) }} · 预计完成后更新下一轮推荐</span>
              <router-link :to="{ name: 'problem-detail', params: { id: item.problemId } }" class="practice-link">
                开始练习
                <svg viewBox="0 0 18 18" fill="none" aria-hidden="true">
                  <path d="M3.5 9h11m-4.25-4.25L14.5 9l-4.25 4.25" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
                </svg>
              </router-link>
            </footer>
          </article>
        </div>

        <div v-else class="empty-state">
          <span class="empty-illustration" aria-hidden="true">
            <svg viewBox="0 0 48 48" fill="none">
              <rect x="7" y="9" width="34" height="30" rx="6" stroke="currentColor" stroke-width="1.8" />
              <path d="M14 19h20M14 25h13M14 31h8" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" />
            </svg>
          </span>
          <div>
            <span>本轮暂无题目</span>
            <h3>{{ result.focusPoints.length ? '符合条件的题目已经练完' : '这一轮，先去看看新题目' }}</h3>
            <p>{{ result.message }}</p>
          </div>
          <router-link to="/" class="browse-link">浏览题库 <span>→</span></router-link>
        </div>
      </section>

    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { getPersonalizedRecommendations } from '../../api/recommendation'

const loading = ref(true)
const error = ref('')
const result = ref(null)
const viewStatus = ref('')
let pendingPollTimer = null

const difficultyLevels = [
  { value: 1, label: '简单' },
  { value: 2, label: '中等' },
  { value: 3, label: '困难' },
]

const difficulty = computed(() => {
  const target = result.value?.difficultyProfile?.targetDifficulty || 1
  return difficultyLevels.find((item) => item.value === target) || difficultyLevels[0]
})

const activeWeights = computed(() => {
  const weights = result.value?.effectiveWeights
  if (!weights) return []
  return [
    { key: 'knowledge', label: '知识点', value: weights.knowledgePoint },
    { key: 'difficulty', label: '难度', value: weights.difficulty },
    { key: 'error', label: '错误类型', value: weights.errorType },
  ].filter((item) => Number(item.value) > 0)
})

function formatNumber(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number.toFixed(1) : '0.0'
}

function formatWeight(value) {
  const number = Number(value) * 100
  return Number.isFinite(number) ? `${Number(number.toFixed(1))}%` : '0%'
}

function progressionLabel(difficulty) {
  if (Number(difficulty) === 1) return '简单热身'
  if (Number(difficulty) === 2) return '中等巩固'
  return '困难挑战'
}

function clampPercent(value) {
  return `${Math.max(0, Math.min(100, Number(value) || 0))}%`
}

function clearPendingPoll() {
  if (pendingPollTimer) clearTimeout(pendingPollTimer)
  pendingPollTimer = null
}

function schedulePendingPoll() {
  clearPendingPoll()
  pendingPollTimer = setTimeout(() => load({ background: true }), 30_000)
}

async function load({ background = false } = {}) {
  if (!background) loading.value = true
  if (!background) error.value = ''
  try {
    const view = await getPersonalizedRecommendations()
    viewStatus.value = view?.status || 'READY'
    result.value = view?.recommendation || null
    clearPendingPoll()
    if (viewStatus.value === 'PENDING') schedulePendingPoll()
  } catch (requestError) {
    if (!background) {
      error.value = requestError?.response?.data?.message || requestError?.message || '推荐练习加载失败，请稍后重试'
    } else if (viewStatus.value === 'PENDING') {
      schedulePendingPoll()
    }
  } finally {
    if (!background) loading.value = false
  }
}

onMounted(() => load())
onUnmounted(clearPendingPoll)
</script>

<style scoped>
.recommendation-page {
  --rec-ink: var(--cl-text, #262626);
  --rec-orange: #d96f32;
  --rec-orange-soft: #fff0e4;
  display: grid;
  gap: 22px;
  padding: 8px 0 48px;
  color: var(--rec-ink);
}

.panel-head span, .section-index, .formula-title span {
  color: var(--rec-orange);
  font-family: var(--cl-font-mono);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: .16em;
}

.signal-grid { display: grid; grid-template-columns: minmax(0, .86fr) minmax(0, 1.14fr); gap: 14px; }
.signal-panel {
  min-width: 0;
  padding: 23px 24px 22px;
  border: 1px solid var(--cl-border);
  border-radius: 16px;
  background: var(--cl-surface);
  box-shadow: 0 10px 28px rgba(36, 48, 66, .035);
}
.panel-head { display: flex; align-items: flex-start; justify-content: space-between; }
.panel-head h2 { margin: 5px 0 0; font-size: 17px; letter-spacing: -.02em; }
.panel-head small { color: var(--cl-border-strong); font-family: var(--cl-font-mono); font-size: 12px; font-weight: 800; }
.target-row { display: flex; margin-top: 23px; align-items: center; gap: 16px; }
.target-row > strong { color: var(--rec-orange); font-size: clamp(36px, 4vw, 51px); letter-spacing: -.06em; line-height: 1; }
.target-row > div { padding-left: 16px; border-left: 1px solid var(--cl-border); }
.target-row span { color: var(--cl-text-muted); font-size: 10px; }
.target-row p { margin: 3px 0 0; color: var(--cl-text-secondary); font-size: 12px; font-weight: 650; }
.difficulty-scale { display: grid; margin-top: 22px; grid-template-columns: repeat(3, 1fr); gap: 6px; }
.difficulty-step { display: grid; gap: 7px; color: var(--cl-text-muted); font-size: 10px; }
.difficulty-step i { display: block; height: 5px; border-radius: 99px; background: var(--cl-chip-bg); }
.difficulty-step.is-lower i { background: #b8d7f4; }
.difficulty-step.is-target { color: var(--rec-ink); font-weight: 750; }
.difficulty-step.is-target i { background: var(--rec-orange); box-shadow: 0 0 0 3px rgba(217, 111, 50, .10); }
.panel-summary { min-height: 36px; margin: 18px 0 0; color: var(--cl-text-secondary); font-size: 12px; line-height: 1.6; }

.focus-list { display: grid; margin-top: 19px; gap: 15px; }
.focus-row { display: grid; gap: 8px; }
.focus-main { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.focus-name { display: flex; min-width: 0; align-items: center; flex-wrap: wrap; gap: 7px; }
.focus-name strong { font-size: 13px; }
.focus-name span {
  padding: 2px 7px;
  border-radius: 4px;
  color: #a34f22;
  background: var(--rec-orange-soft);
  font-size: 9px;
  font-weight: 700;
}
:global(:root[data-theme='dark']) .focus-name span { color: #ffbd8e; background: #402b20; }
.focus-stats { display: flex; flex-shrink: 0; align-items: baseline; gap: 10px; }
.focus-stats span { color: var(--cl-text-muted); font-size: 10px; }
.focus-stats b { color: var(--cl-text-secondary); font-family: var(--cl-font-mono); font-size: 12px; }
.mastery-track { overflow: hidden; height: 4px; border-radius: 99px; background: var(--cl-chip-bg); }
.mastery-track i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #f2a45f, var(--rec-orange)); }
.focus-empty { display: flex; min-height: 142px; align-items: center; gap: 14px; }
.focus-empty-mark { display: grid; width: 42px; height: 42px; flex: 0 0 auto; place-items: center; border-radius: 12px; color: var(--rec-orange); background: var(--cl-accent-soft); font-size: 20px; }
.focus-empty strong { font-size: 13px; }
.focus-empty p { max-width: 360px; margin: 4px 0 0; color: var(--cl-text-muted); font-size: 11px; line-height: 1.6; }

.formula-strip {
  display: flex;
  padding: 14px 18px;
  align-items: center;
  gap: 25px;
  border: 1px solid var(--cl-border);
  border-radius: 12px;
  background: var(--cl-surface-subtle);
}
.formula-title { display: grid; min-width: 135px; gap: 1px; }
.formula-title span { color: var(--cl-text-muted); font-size: 8px; }
.formula-title strong { font-size: 12px; }
.weight-item { display: flex; min-width: 87px; align-items: center; gap: 8px; }
.weight-swatch { width: 3px; height: 26px; border-radius: 99px; background: var(--cl-action); }
.swatch-difficulty { background: var(--rec-orange); }
.swatch-error { background: #3fa780; }
.weight-item div { display: grid; }
.weight-item small { color: var(--cl-text-muted); font-size: 9px; }
.weight-item strong { font-family: var(--cl-font-mono); font-size: 13px; }
.formula-strip p { margin: 0 0 0 auto; padding-left: 20px; border-left: 1px solid var(--cl-border); color: var(--cl-text-muted); font-size: 10px; line-height: 1.55; }

.results-section { display: grid; gap: 15px; }
.results-head { display: flex; padding: 5px 2px 0; align-items: flex-end; justify-content: space-between; gap: 16px; }
.results-head h2 { margin: 4px 0 0; font-size: 24px; letter-spacing: -.035em; }
.results-head p { margin: 0 0 3px; color: var(--cl-text-muted); font-size: 11px; }
.recommendation-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.recommendation-card {
  position: relative;
  display: flex;
  min-width: 0;
  padding: 21px 22px 18px;
  flex-direction: column;
  border: 1px solid var(--cl-border);
  border-radius: 16px;
  background: var(--cl-surface);
  box-shadow: 0 8px 24px rgba(36, 48, 66, .035);
  transition: border-color .18s ease, box-shadow .18s ease, transform .18s ease;
}
.recommendation-card:hover { border-color: var(--cl-border-strong); box-shadow: 0 13px 32px rgba(36, 48, 66, .07); transform: translateY(-2px); }
.recommendation-card:first-child {
  grid-column: 1 / -1;
  padding: 25px 27px 21px;
  border-color: #efd4bd;
  background:
    radial-gradient(circle at 96% 0, rgba(255, 161, 22, .14), transparent 26%),
    linear-gradient(135deg, var(--cl-surface) 42%, var(--cl-accent-soft));
}
:global(:root[data-theme='dark']) .recommendation-card:first-child { border-color: #4b3929; }
.card-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.rank-mark { display: flex; align-items: baseline; gap: 8px; }
.rank-mark span { color: var(--cl-text-muted); font-size: 9px; font-weight: 700; letter-spacing: .08em; }
.rank-mark strong { color: var(--cl-text-muted); font-family: Georgia, 'Times New Roman', serif; font-size: 24px; font-weight: 500; line-height: 1; }
.recommendation-card:first-child .rank-mark strong { color: var(--rec-orange); font-size: 28px; }
.card-status { display: flex; align-items: flex-start; gap: 12px; }
.difficulty-pill { padding: 4px 9px; border-radius: 999px; font-size: 10px; font-weight: 750; }
.difficulty-1 { color: #19734e; background: #e6f6ed; }
.difficulty-2 { color: #9a5c0b; background: #fff0d7; }
.difficulty-3 { color: #a83c37; background: #fde5e2; }
:global(:root[data-theme='dark']) .difficulty-1 { color: #6edba8; background: #173929; }
:global(:root[data-theme='dark']) .difficulty-2 { color: #ffc975; background: #3b2c16; }
:global(:root[data-theme='dark']) .difficulty-3 { color: #ff9b97; background: #412326; }
.score-dial { display: grid; width: 60px; height: 60px; margin-top: -4px; place-content: center; border: 1px solid var(--cl-border); border-radius: 50%; text-align: center; background: var(--cl-surface); }
.score-dial small { color: var(--cl-text-muted); font-size: 8px; line-height: 1.2; }
.score-dial strong { font-family: var(--cl-font-mono); font-size: 15px; line-height: 1.35; }
.recommendation-card:first-child .score-dial { width: 68px; height: 68px; border-color: #edc7a9; }
.card-body { margin-top: 13px; }
.recommendation-card h3 { margin: 0; font-size: 18px; letter-spacing: -.025em; line-height: 1.45; }
.recommendation-card:first-child h3 { font-size: clamp(22px, 2.4vw, 30px); letter-spacing: -.04em; }
.recommendation-card h3 a { color: var(--rec-ink); }
.recommendation-card h3 a:hover { color: var(--cl-action); }
.recommendation-card h3 a span { margin-right: 8px; color: var(--cl-text-muted); font-family: var(--cl-font-mono); font-size: .58em; font-weight: 500; }
.knowledge-tags { display: flex; margin-top: 10px; flex-wrap: wrap; gap: 6px; }
.knowledge-tags span { padding: 3px 8px; border: 1px solid var(--cl-border); border-radius: 5px; color: var(--cl-text-secondary); background: var(--cl-surface); font-size: 10px; }
.knowledge-tags span.is-matched { border-color: #efdbc5; color: #9d4f23; background: var(--rec-orange-soft); font-weight: 650; }
:global(:root[data-theme='dark']) .knowledge-tags span.is-matched { border-color: #553b29; color: #ffbd8e; background: #38271d; }
.reason-block { display: flex; margin-top: 16px; padding: 13px 14px; align-items: flex-start; gap: 11px; border-left: 3px solid var(--rec-orange); border-radius: 0 9px 9px 0; background: color-mix(in srgb, var(--cl-surface-subtle) 86%, transparent); }
.reason-mark { padding-top: 2px; color: var(--rec-orange); font-family: var(--cl-font-mono); font-size: 8px; font-weight: 800; letter-spacing: .08em; }
.reason-block p { margin: 0; color: var(--cl-text-secondary); font-size: 12px; line-height: 1.72; }
.score-breakdown { display: flex; margin-top: 15px; flex-wrap: wrap; gap: 9px 20px; }
.score-breakdown > div { display: grid; min-width: 150px; flex: 1; grid-template-columns: auto 1fr auto; align-items: center; gap: 8px; }
.score-breakdown span { color: var(--cl-text-muted); font-size: 9px; }
.score-breakdown i { overflow: hidden; height: 3px; border-radius: 99px; background: var(--cl-chip-bg); }
.score-breakdown b { display: block; height: 100%; border-radius: inherit; background: var(--cl-action); }
.score-breakdown > div:nth-child(2) b { background: var(--rec-orange); }
.score-breakdown strong { color: var(--cl-text-secondary); font-family: var(--cl-font-mono); font-size: 10px; }
.card-footer { display: flex; margin-top: 17px; padding-top: 14px; align-items: center; justify-content: space-between; gap: 12px; border-top: 1px solid var(--cl-border); }
.card-footer > span { color: var(--cl-text-muted); font-size: 9px; }
.practice-link { display: inline-flex; padding: 8px 12px; align-items: center; gap: 5px; border-radius: 7px; color: #fff; background: var(--rec-ink); font-size: 11px; font-weight: 700; transition: gap .16s ease, background .16s ease; }
.recommendation-card:first-child .practice-link { padding: 9px 15px; color: #fff; background: var(--rec-orange); }
.practice-link:hover { gap: 9px; background: var(--cl-action); }
.practice-link svg { width: 14px; height: 14px; }

.empty-state { display: flex; padding: 34px; align-items: center; gap: 18px; border: 1px dashed var(--cl-border-strong); border-radius: 16px; background: var(--cl-surface); }
.empty-illustration { display: grid; width: 62px; height: 62px; flex: 0 0 auto; place-items: center; border-radius: 16px; color: var(--rec-orange); background: var(--cl-accent-soft); }
.empty-illustration svg { width: 40px; height: 40px; }
.empty-state > div { min-width: 0; }
.empty-state div > span { color: var(--rec-orange); font-size: 9px; font-weight: 750; letter-spacing: .08em; }
.empty-state h3 { margin: 3px 0 4px; font-size: 17px; }
.empty-state p { margin: 0; color: var(--cl-text-muted); font-size: 12px; line-height: 1.65; }
.browse-link { margin-left: auto; flex: 0 0 auto; padding: 9px 13px; border: 1px solid var(--cl-border-strong); border-radius: 7px; font-size: 11px; font-weight: 700; }
.browse-link span { margin-left: 5px; color: var(--rec-orange); }
.pending-state {
  position: relative;
  display: grid;
  overflow: hidden;
  min-height: 330px;
  padding: 38px 40px;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 32px;
  border: 1px solid var(--cl-border);
  border-radius: 18px;
  background:
    radial-gradient(circle at 7% 50%, rgba(255, 161, 22, .14), transparent 24%),
    var(--cl-surface);
}
.pending-visual {
  position: relative;
  display: grid;
  width: 146px;
  height: 146px;
  place-items: center;
  border-radius: 50%;
  background: var(--cl-surface-subtle);
}
.pending-ring {
  position: absolute;
  inset: 9px;
  border: 1px dashed var(--cl-border-strong);
  border-radius: 50%;
  animation: pending-turn 18s linear infinite;
}
.pending-ring::before {
  position: absolute;
  top: -4px;
  left: 50%;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--rec-orange);
  box-shadow: 0 0 0 4px rgba(217, 111, 50, .14);
  content: '';
}
.pending-horizon { position: absolute; right: 30px; bottom: 38px; left: 30px; height: 1px; background: var(--cl-border); }
.pending-visual strong { display: flex; align-items: baseline; gap: 3px; color: var(--rec-orange); font-family: var(--cl-font-mono); font-size: 39px; letter-spacing: -.08em; }
.pending-visual small { color: var(--cl-text-muted); font-family: var(--cl-font-sans); font-size: 10px; letter-spacing: 0; }
.pending-copy { max-width: 650px; }
.pending-copy h2 { margin: 7px 0 0; font-size: clamp(24px, 3vw, 34px); letter-spacing: -.045em; }
.pending-steps { display: flex; margin-top: 21px; align-items: center; flex-wrap: wrap; gap: 8px; color: var(--cl-text-muted); font-size: 10px; }
.pending-steps span { display: inline-flex; padding: 6px 9px; align-items: center; gap: 6px; border: 1px solid var(--cl-border); border-radius: 7px; background: var(--cl-surface-subtle); }
.pending-steps span i { display: grid; width: 16px; height: 16px; place-items: center; border-radius: 50%; background: var(--cl-chip-bg); font-family: var(--cl-font-mono); font-size: 8px; font-style: normal; }
.pending-steps span.is-done { border-color: #eddbc7; color: #9a5429; background: var(--rec-orange-soft); }
.pending-steps span.is-done i { color: #fff; background: var(--rec-orange); }
.pending-steps b { color: var(--cl-border-strong); font-weight: 400; }
.loading-layout { display: grid; gap: 14px; }
.loading-panels, .loading-cards { display: grid; grid-template-columns: repeat(2, 1fr); gap: 14px; }
.skeleton { display: block; border: 1px solid var(--cl-border); border-radius: 16px; background: linear-gradient(100deg, var(--cl-surface-subtle) 25%, var(--cl-surface) 42%, var(--cl-surface-subtle) 60%); background-size: 300% 100%; animation: recommendation-shimmer 1.35s ease infinite; }
.panel-skeleton { height: 246px; }
.card-skeleton { height: 285px; }
.small-skeleton { height: 250px; }
.request-error { border-radius: 12px; }
.text-action { margin-top: 6px; padding: 0; border: 0; color: inherit; background: transparent; font-size: 12px; font-weight: 700; cursor: pointer; text-decoration: underline; }

@keyframes recommendation-shimmer { to { background-position: -100% 0; } }
@keyframes pending-turn { to { transform: rotate(360deg); } }
@media (prefers-reduced-motion: reduce) { .skeleton, .pending-ring { animation: none; } .recommendation-card, .practice-link { transition: none; } }
@media (max-width: 900px) {
  .signal-grid { grid-template-columns: 1fr; }
  .formula-strip { align-items: flex-start; flex-wrap: wrap; }
  .formula-strip p { width: 100%; margin-left: 0; padding: 10px 0 0; border-top: 1px solid var(--cl-border); border-left: 0; }
  .pending-state { grid-template-columns: auto 1fr; }
  .pending-state > .el-button { grid-column: 2; justify-self: start; }
}
@media (max-width: 680px) {
  .recommendation-page { gap: 16px; }
  .signal-panel { padding: 20px 18px; }
  .formula-strip { gap: 16px; }
  .results-head { align-items: flex-start; flex-direction: column; gap: 5px; }
  .recommendation-grid, .loading-panels, .loading-cards { grid-template-columns: 1fr; }
  .recommendation-card:first-child { grid-column: auto; padding: 21px 18px 18px; }
  .recommendation-card { padding: 19px 17px 16px; }
  .card-footer { align-items: flex-start; flex-direction: column; }
  .empty-state { padding: 24px 18px; align-items: flex-start; flex-wrap: wrap; }
  .browse-link { margin-left: 80px; }
  .pending-state { padding: 25px 20px; grid-template-columns: 1fr; gap: 20px; }
  .pending-visual { width: 108px; height: 108px; }
  .pending-state > .el-button { grid-column: auto; }
}
</style>
