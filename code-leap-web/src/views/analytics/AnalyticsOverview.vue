<template>
  <div class="analytics-page">
    <header class="page-heading">
      <div>
        <h2 class="page-title">学情分析</h2>
        <p class="page-description">查看提交统计和知识点分布。</p>
      </div>
      <router-link to="/diagnosis">
        <el-button>查看错题</el-button>
      </router-link>
    </header>

    <section class="empty-panel simple-empty">
      <div class="empty-mark" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none">
          <path d="M5 18V9m7 9V5m7 13v-7" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
        </svg>
      </div>
      <h3>暂无学情数据</h3>
      <p>完成提交后，这里会显示统计结果。</p>
      <router-link to="/"><el-button type="primary">去刷题</el-button></router-link>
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
</style>
