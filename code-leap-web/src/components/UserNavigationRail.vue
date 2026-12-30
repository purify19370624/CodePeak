<template>
  <aside class="side-rail">
    <div class="rail-inner">
      <router-link class="rail-brand" to="/" aria-label="CodeLeap 首页">
        <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path d="M8.4 7 3.8 12l4.6 5M15.6 7l4.6 5-4.6 5M13.7 5.5l-3.4 13" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
        <strong>CodeLeap</strong>
      </router-link>

      <nav class="rail-nav" aria-label="学习导航">
        <router-link to="/">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="M4 4.5h12v11H4zM4 8h12M8 4.5v11" stroke="currentColor" stroke-width="1.5" /></svg>
          题目
        </router-link>
        <router-link to="/analytics">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="M4 16V9m4 7V5m4 11v-4m4 4V7" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" /></svg>
          学情分析
        </router-link>
        <router-link to="/recommendation">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="m10 3 1.7 3.5 3.8.5-2.8 2.7.7 3.8L10 11.7l-3.4 1.8.7-3.8L4.5 7l3.8-.5z" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round" /></svg>
          推荐练习
        </router-link>
      </nav>

      <div class="rail-divider" />
      <section class="my-lists" aria-labelledby="profile-my-lists-title">
        <header>
          <button
            class="lists-toggle"
            type="button"
            aria-controls="profile-favorite-folders"
            :aria-expanded="listsExpanded"
            @click="listsExpanded = !listsExpanded"
          >
            <h2 id="profile-my-lists-title">我的题单</h2>
            <span>{{ favoriteCount }}</span>
            <svg :class="{ open: listsExpanded }" viewBox="0 0 16 16" fill="none" aria-hidden="true">
              <path d="m4 6 4 4 4-4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </button>
          <button class="add-folder-button" type="button" aria-label="新建收藏夹" title="新建收藏夹" @click="openNewFolder">＋</button>
        </header>

        <div
          id="profile-favorite-folders"
          class="lists-collapse"
          :class="{ open: listsExpanded }"
          :aria-hidden="!listsExpanded"
          :inert="!listsExpanded ? '' : null"
        >
          <div class="lists-collapse-inner">
            <div v-for="folder in favoriteFolders" :key="folder.id" class="favorite-folder">
              <div class="folder-heading">
                <button
                  class="folder-toggle"
                  type="button"
                  :aria-expanded="expandedFolderIds.has(folder.id)"
                  @click="toggleFolder(folder.id)"
                >
                  <svg :class="{ open: expandedFolderIds.has(folder.id) }" viewBox="0 0 14 14" fill="none" aria-hidden="true">
                    <path d="m5 3 4 4-4 4" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
                  </svg>
                  <strong>{{ folder.name }}</strong>
                  <span>{{ folder.problemCount }}</span>
                </button>
                <button
                  class="folder-delete"
                  type="button"
                  :disabled="deletingFolderId === folder.id"
                  :aria-label="`删除收藏夹 ${folder.name}`"
                  :title="deletingFolderId === folder.id ? '正在删除' : '删除收藏夹'"
                  @click="deleteFolder(folder)"
                >
                  <svg viewBox="0 0 16 16" fill="none" aria-hidden="true">
                    <path d="M3.5 5h9M6 5V3.5h4V5m-5 0 .5 7.5h5L11 5M6.5 7v3.5M9.5 7v3.5" stroke="currentColor" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round" />
                  </svg>
                </button>
              </div>
              <div class="folder-collapse" :class="{ open: expandedFolderIds.has(folder.id) }">
                <div class="folder-collapse-inner">
                  <div v-if="folder.problems.length" class="favorite-list">
                    <div v-for="item in folder.problems" :key="item.id" class="favorite-item">
                      <router-link :to="`/problems/${item.id}`">
                        <i :class="difficultyTone(item.difficulty)" />
                        <span><template v-if="item.problemNo != null">#{{ item.problemNo }} </template>{{ item.title }}</span>
                      </router-link>
                      <button
                        type="button"
                        :disabled="pendingKey === `${folder.id}:${item.id}`"
                        :aria-label="`从 ${folder.name} 移除 ${item.title}`"
                        title="从收藏夹移除"
                        @click="removeFromFolder(folder, item)"
                      >×</button>
                    </div>
                  </div>
                  <p v-else class="favorite-empty">暂无题目</p>
                </div>
              </div>
            </div>
            <p v-if="!favoriteFolders.length && !loading" class="favorite-empty">暂无收藏夹</p>
          </div>
        </div>
      </section>
    </div>

    <el-dialog v-model="folderDialogOpen" title="新建收藏夹" width="min(92vw, 380px)" append-to-body>
      <el-input
        v-model="newFolderName"
        maxlength="50"
        show-word-limit
        placeholder="输入收藏夹名称"
        @keyup.enter="submitNewFolder"
      />
      <template #footer>
        <el-button @click="folderDialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="creatingFolder" @click="submitNewFolder">创建</el-button>
      </template>
    </el-dialog>
  </aside>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import {
  createFavoriteFolder,
  deleteFavoriteFolder,
  listFavoriteFolders,
  removeFavoriteFromFolder,
} from '../api/problem'

const favoriteFolders = ref([])
const listsExpanded = ref(true)
const expandedFolderIds = ref(new Set())
const foldersInitialized = ref(false)
const loading = ref(true)
const pendingKey = ref('')
const folderDialogOpen = ref(false)
const newFolderName = ref('')
const creatingFolder = ref(false)
const deletingFolderId = ref(null)

const favoriteCount = computed(() => new Set(
  favoriteFolders.value.flatMap((folder) => folder.problems.map((item) => item.id)),
).size)

function difficultyTone(value) {
  if (value === 1) return 'easy'
  if (value === 2) return 'medium'
  return 'hard'
}

async function loadFavoriteFolders() {
  loading.value = true
  try {
    const folders = await listFavoriteFolders()
    favoriteFolders.value = folders || []
    if (!foldersInitialized.value) {
      const expanded = new Set()
      if (favoriteFolders.value[0]) expanded.add(favoriteFolders.value[0].id)
      expandedFolderIds.value = expanded
      foldersInitialized.value = true
    }
  } catch {
    favoriteFolders.value = []
  } finally {
    loading.value = false
  }
}

function toggleFolder(folderId) {
  const next = new Set(expandedFolderIds.value)
  if (next.has(folderId)) next.delete(folderId)
  else next.add(folderId)
  expandedFolderIds.value = next
}

async function removeFromFolder(folder, item) {
  const key = `${folder.id}:${item.id}`
  if (pendingKey.value === key) return
  pendingKey.value = key
  try {
    await removeFavoriteFromFolder(folder.id, item.id)
    await loadFavoriteFolders()
  } catch {
    // 请求层负责展示错误，保留当前收藏内容。
  } finally {
    pendingKey.value = ''
  }
}

async function deleteFolder(folder) {
  if (deletingFolderId.value === folder.id) return
  const detail = folder.problemCount
    ? `收藏夹中的 ${folder.problemCount} 道题会从该收藏夹移除，题目本身不会被删除。`
    : '删除后无法恢复。'
  try {
    await ElMessageBox.confirm(`确定删除收藏夹「${folder.name}」？${detail}`, '删除收藏夹', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  deletingFolderId.value = folder.id
  try {
    await deleteFavoriteFolder(folder.id)
    const next = new Set(expandedFolderIds.value)
    next.delete(folder.id)
    expandedFolderIds.value = next
    ElMessage.success('收藏夹已删除')
    await loadFavoriteFolders()
  } catch {
    // 请求层负责展示错误，保留当前收藏夹。
  } finally {
    deletingFolderId.value = null
  }
}

function openNewFolder() {
  newFolderName.value = ''
  folderDialogOpen.value = true
}

async function submitNewFolder() {
  const name = newFolderName.value.trim()
  if (!name) {
    ElMessage.warning('请输入收藏夹名称')
    return
  }
  creatingFolder.value = true
  try {
    const folder = await createFavoriteFolder(name)
    const next = new Set(expandedFolderIds.value)
    next.add(folder.id)
    expandedFolderIds.value = next
    listsExpanded.value = true
    folderDialogOpen.value = false
    await loadFavoriteFolders()
  } catch {
    // 创建失败的提示由请求层统一处理。
  } finally {
    creatingFolder.value = false
  }
}

onMounted(loadFavoriteFolders)
</script>

<style scoped>
.side-rail {
  width: 100%;
  height: 100%;
  border-right: 1px solid #eceef0;
  background: rgba(255, 255, 255, 0.97);
}

.rail-inner {
  display: flex;
  height: 100%;
  padding: 16px 14px 14px;
  flex-direction: column;
  overflow-y: auto;
  scrollbar-width: thin;
}

.rail-brand {
  display: flex;
  min-height: 42px;
  padding: 0 8px;
  align-items: center;
  gap: 8px;
  color: #222;
}

.rail-brand svg {
  width: 25px;
  height: 25px;
  color: #ffa116;
}

.rail-brand strong {
  font-size: 20px;
  font-weight: 700;
  letter-spacing: -0.045em;
}

.rail-nav {
  display: grid;
  margin-top: 13px;
  gap: 3px;
}

.rail-nav a {
  display: flex;
  min-height: 43px;
  padding: 0 13px;
  align-items: center;
  gap: 11px;
  border-radius: 6px;
  color: #444950;
  font-size: 14px;
  font-weight: 550;
}

.rail-nav a svg {
  width: 19px;
  height: 19px;
}

.rail-nav a:hover {
  background: #f6f7f9;
}

.rail-divider {
  height: 1px;
  margin: 14px 9px 12px;
  background: #e9ebee;
}

.my-lists {
  min-height: 0;
  padding: 1px 2px 0;
}

.my-lists > header {
  display: flex;
  min-height: 32px;
  align-items: center;
  gap: 3px;
}

.lists-toggle {
  display: flex;
  min-width: 0;
  height: 32px;
  padding: 0 4px 0 8px;
  flex: 1;
  align-items: center;
  gap: 6px;
  border: 0;
  border-radius: 5px;
  background: transparent;
  cursor: pointer;
}

.lists-toggle:hover { background: #f5f6f8; }

.lists-toggle h2 {
  margin: 0;
  color: #4e555d;
  font-size: 13px;
  font-weight: 650;
}

.lists-toggle span {
  display: grid;
  min-width: 20px;
  height: 20px;
  padding: 0 5px;
  place-items: center;
  border-radius: 10px;
  color: #7b838c;
  background: #eef1f4;
  font-size: 10px;
  font-variant-numeric: tabular-nums;
}

.lists-toggle svg {
  width: 13px;
  height: 13px;
  margin-left: auto;
  color: #9299a1;
  transition: transform 0.2s ease;
}

.lists-toggle svg.open { transform: rotate(180deg); }

.add-folder-button {
  width: 28px;
  height: 28px;
  padding: 0;
  flex: 0 0 auto;
  border: 0;
  border-radius: 5px;
  color: #727a83;
  background: transparent;
  cursor: pointer;
  font-size: 17px;
}

.add-folder-button:hover { color: #222; background: #eef1f4; }

.lists-collapse,
.folder-collapse {
  display: grid;
  grid-template-rows: 0fr;
  opacity: 0;
  transition: grid-template-rows 0.22s ease, opacity 0.16s ease;
}

.lists-collapse.open,
.folder-collapse.open {
  grid-template-rows: 1fr;
  opacity: 1;
}

.lists-collapse-inner,
.folder-collapse-inner {
  min-height: 0;
  overflow: hidden;
}

.favorite-folder + .favorite-folder { margin-top: 2px; }

.folder-heading {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 2px;
}

.folder-toggle {
  display: flex;
  min-width: 0;
  min-height: 32px;
  flex: 1;
  padding: 0 5px;
  align-items: center;
  gap: 5px;
  border: 0;
  border-radius: 5px;
  color: #606871;
  background: transparent;
  cursor: pointer;
  text-align: left;
}

.folder-toggle:hover { background: #f3f5f7; }

.folder-toggle svg {
  width: 12px;
  height: 12px;
  flex: 0 0 auto;
  color: #949ba3;
  transition: transform 0.18s ease;
}

.folder-toggle svg.open { transform: rotate(90deg); }
.folder-toggle strong { min-width: 0; overflow: hidden; font-size: 11px; font-weight: 600; text-overflow: ellipsis; white-space: nowrap; }
.folder-toggle span { margin-left: auto; color: #9aa0a7; font-size: 10px; font-variant-numeric: tabular-nums; }

.folder-delete {
  display: grid;
  width: 25px;
  height: 25px;
  padding: 0;
  flex: 0 0 auto;
  place-items: center;
  border: 0;
  border-radius: 5px;
  color: #a0a6ad;
  background: transparent;
  cursor: pointer;
  opacity: 0.7;
}

.folder-delete svg { width: 13px; height: 13px; }
.folder-delete:hover, .folder-delete:focus-visible { color: #df3935; background: #fff0ef; opacity: 1; }
.folder-delete:focus-visible { outline: 2px solid rgba(223, 57, 53, 0.25); outline-offset: 1px; }
.folder-delete:disabled { cursor: wait; opacity: 0.35; }

.favorite-list {
  display: grid;
  max-height: 30vh;
  padding-left: 12px;
  gap: 2px;
  overflow-y: auto;
  scrollbar-width: thin;
}

.favorite-item {
  display: flex;
  min-width: 0;
  min-height: 35px;
  align-items: center;
  border-radius: 5px;
}

.favorite-item:hover { background: #f3f5f7; }

.favorite-item a {
  display: flex;
  min-width: 0;
  flex: 1;
  padding: 7px 4px 7px 8px;
  align-items: center;
  gap: 7px;
  color: #555c64;
  font-size: 11px;
}

.favorite-item i {
  width: 6px;
  height: 6px;
  flex: 0 0 auto;
  border-radius: 50%;
}

.favorite-item i.easy { background: #00af9b; }
.favorite-item i.medium { background: #ffa116; }
.favorite-item i.hard { background: #ef4743; }

.favorite-item a span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.favorite-item > button {
  width: 28px;
  height: 28px;
  padding: 0;
  flex: 0 0 auto;
  border: 0;
  border-radius: 50%;
  color: #a0a6ad;
  background: transparent;
  cursor: pointer;
  font-size: 16px;
}

.favorite-item > button:hover {
  color: #df3935;
  background: #fff0ef;
}

.favorite-empty {
  margin: 3px 8px 0;
  color: #9a9fa6;
  font-size: 10px;
  line-height: 1.6;
}
</style>
