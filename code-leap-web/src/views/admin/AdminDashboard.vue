<template>
  <div class="admin-dashboard">
    <header class="page-heading">
      <div>
        <h2 class="page-title">管理后台</h2>
        <p class="page-description">管理题目、知识点和用户权限。</p>
      </div>
      <router-link to="/admin/problems">
        <el-button type="primary">新建题目</el-button>
      </router-link>
    </header>

    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon class="dashboard-alert" />

    <section class="admin-metrics" aria-label="后台数据概览">
      <div>
        <span>题目总数</span>
        <strong class="mono">{{ loading ? '—' : stats.problems }}</strong>
        <small>包含草稿与已发布题目</small>
      </div>
      <div>
        <span>用户总数</span>
        <strong class="mono">{{ loading ? '—' : stats.users }}</strong>
        <small>管理账号状态与角色</small>
      </div>
      <div>
        <span>知识点总数</span>
        <strong class="mono">{{ loading ? '—' : stats.tags }}</strong>
        <small>用于题库筛选与分类</small>
      </div>
    </section>

    <section class="admin-sections">
      <article>
        <div class="section-index mono">01</div>
        <div>
          <h3>题目管理</h3>
          <p>创建和编辑题目，维护测试用例，完成验题与版本发布。</p>
        </div>
        <router-link to="/admin/problems">进入题目管理 →</router-link>
      </article>
      <article>
        <div class="section-index mono">02</div>
        <div>
          <h3>知识点管理</h3>
          <p>维护知识点名称和说明，供题目分类及用户筛选使用。</p>
        </div>
        <router-link to="/admin/tags">进入知识点管理 →</router-link>
      </article>
      <article>
        <div class="section-index mono">03</div>
        <div>
          <h3>用户管理</h3>
          <p>搜索用户，设置账号状态，并分配普通用户或管理员角色。</p>
        </div>
        <router-link to="/admin/users">进入用户管理 →</router-link>
      </article>
    </section>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { listAdminProblems, listTags } from '../../api/problem'
import { listUsers } from '../../api/user'

const loading = ref(true)
const error = ref('')
const stats = reactive({ problems: 0, users: 0, tags: 0 })

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [problems, users, tags] = await Promise.all([
      listAdminProblems({ pageNum: 1, pageSize: 1 }),
      listUsers({ pageNum: 1, pageSize: 1 }),
      listTags(),
    ])
    stats.problems = problems.total ?? 0
    stats.users = users.total ?? 0
    stats.tags = Array.isArray(tags) ? tags.length : 0
  } catch (e) {
    error.value = e?.message || '后台数据加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.dashboard-alert {
  margin-bottom: 16px;
}

.admin-metrics {
  display: grid;
  margin-bottom: 18px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  overflow: hidden;
  border: 1px solid var(--cl-border);
  border-radius: 10px;
  background: #fff;
}

.admin-metrics > div {
  display: grid;
  min-height: 132px;
  padding: 22px 24px;
  align-content: center;
  gap: 4px;
}

.admin-metrics > div + div {
  border-left: 1px solid var(--cl-border);
}

.admin-metrics span {
  color: #6f7988;
  font-size: 12px;
  font-weight: 650;
}

.admin-metrics strong {
  color: #232a34;
  font-size: 32px;
  font-weight: 720;
  letter-spacing: -0.04em;
}

.admin-metrics small {
  color: #98a1ad;
  font-size: 11px;
}

.admin-sections {
  overflow: hidden;
  border: 1px solid var(--cl-border);
  border-radius: 10px;
  background: #fff;
}

.admin-sections article {
  display: grid;
  min-height: 112px;
  padding: 22px 24px;
  grid-template-columns: 42px minmax(0, 1fr) auto;
  align-items: center;
  gap: 12px;
  border-bottom: 1px solid var(--cl-border);
}

.admin-sections article:last-child {
  border-bottom: 0;
}

.section-index {
  color: var(--cl-accent);
  font-size: 11px;
  font-weight: 700;
}

.admin-sections h3 {
  margin: 0 0 5px;
  color: #2a313b;
  font-size: 15px;
}

.admin-sections p {
  margin: 0;
  color: #737d8b;
  font-size: 12px;
  line-height: 1.6;
}

.admin-sections a {
  color: var(--cl-accent-dark);
  font-size: 12px;
  font-weight: 650;
  white-space: nowrap;
}

@media (max-width: 760px) {
  .admin-metrics {
    grid-template-columns: 1fr;
  }

  .admin-metrics > div {
    min-height: 96px;
  }

  .admin-metrics > div + div {
    border-top: 1px solid var(--cl-border);
    border-left: 0;
  }

  .admin-sections article {
    grid-template-columns: 34px minmax(0, 1fr);
  }

  .admin-sections a {
    grid-column: 2;
  }
}
</style>
