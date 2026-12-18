import { nextTick } from 'vue'

/**
 * 翻页只更新列表数据，结束后恢复用户原来的视口位置。
 * 这样即使异步布局或路由同步试图改变滚动位置，也不会把用户带回页首。
 */
export function useScrollPreserver() {
  async function preserveScroll(action) {
    const left = window.scrollX
    const top = window.scrollY
    try {
      return await action()
    } finally {
      await nextTick()
      if (Math.abs(window.scrollX - left) > 1 || Math.abs(window.scrollY - top) > 1) {
        window.scrollTo({ left, top, behavior: 'auto' })
      }
    }
  }

  return { preserveScroll }
}
