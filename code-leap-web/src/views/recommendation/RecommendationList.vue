<template>
  <div class="recommendation-page">
    <header class="page-heading">
      <div>
        <h2 class="page-title">推荐练习</h2>
        <p class="page-description">根据错题记录推荐下一题。</p>
      </div>
      <router-link to="/">
        <el-button type="primary">浏览题库</el-button>
      </router-link>
    </header>

    <section class="empty-panel simple-empty">
      <div class="empty-mark" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none">
          <path d="M6 6h12v12H6zM9 10h6m-6 3h4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
      </div>
      <h3>暂无推荐题目</h3>
      <p>完成一次未通过的提交后，这里会显示推荐练习。</p>
      <div class="empty-actions">
        <router-link to="/"><el-button type="primary">去刷题</el-button></router-link>
        <router-link to="/diagnosis"><el-button>查看错题</el-button></router-link>
      </div>
    </section>
  </div>
</template>

<style scoped>
.simple-empty {
  min-height: 420px;
  align-content: center;
  gap: 8px;
  text-align: center;
}

.empty-mark {
  display: grid;
  width: 48px;
  height: 48px;
  margin-bottom: 6px;
  place-items: center;
  border-radius: 10px;
  color: var(--cl-accent-dark);
  background: var(--cl-accent-soft);
}

.empty-mark svg {
  width: 24px;
  height: 24px;
}

h3 {
  margin: 0;
  color: #2b323c;
  font-size: 16px;
}

p {
  margin: 0 0 12px;
  color: var(--cl-text-secondary);
  font-size: 13px;
}

.empty-actions {
  display: flex;
  gap: 8px;
}
</style>
