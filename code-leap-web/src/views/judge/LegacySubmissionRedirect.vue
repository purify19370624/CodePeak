<template>
  <div class="legacy-submission-redirect" role="status">
    <span class="redirect-spinner" aria-hidden="true" />
    <span>正在打开提交记录…</span>
  </div>
</template>

<script setup>
import { onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getJudge } from '../../api/judge'
import { submissionDetailRoute } from '../../utils/judge'

const route = useRoute()
const router = useRouter()

onMounted(async () => {
  try {
    const submission = await getJudge(route.params.id, { silent: true })
    if (submission?.problemId != null) {
      await router.replace(submissionDetailRoute(submission.problemId, route.params.id))
      return
    }
  } catch {
    // Invalid or expired legacy links should still lead somewhere useful.
  }
  await router.replace({ name: 'problem-list' })
})
</script>

<style scoped>
.legacy-submission-redirect {
  display: flex;
  min-height: 50vh;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--cl-text-secondary, #778190);
  font-size: 13px;
}

.redirect-spinner {
  width: 16px;
  height: 16px;
  border: 2px solid var(--cl-border, #e4e8ed);
  border-top-color: var(--cl-accent, #ffa116);
  border-radius: 50%;
  animation: redirect-spin 0.8s linear infinite;
}

@keyframes redirect-spin {
  to { transform: rotate(360deg); }
}
</style>
