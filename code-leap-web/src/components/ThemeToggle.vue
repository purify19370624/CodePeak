<template>
  <button
    class="theme-toggle"
    type="button"
    :aria-label="isDark ? '切换到白天模式' : '切换到黑夜模式'"
    :title="isDark ? '切换到白天模式' : '切换到黑夜模式'"
    @click="toggleTheme"
  >
    <svg v-if="isDark" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <circle cx="12" cy="12" r="4" />
      <path d="M12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M18.7 5.3l-1.4 1.4M6.7 17.3l-1.4 1.4" />
    </svg>
    <svg v-else viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d="M19.2 15.5A8 8 0 0 1 8.5 4.8 8 8 0 1 0 19.2 15.5Z" />
    </svg>
  </button>
</template>

<script setup>
import { useTheme } from '../composables/useTheme'

const { isDark, toggleTheme } = useTheme()
</script>

<style scoped>
.theme-toggle {
  position: fixed;
  z-index: 25;
  bottom: 16px;
  left: 60px;
  display: grid;
  width: 36px;
  height: 36px;
  padding: 0;
  place-items: center;
  border: 0;
  border-radius: 50%;
  color: #68737f;
  background: transparent;
  opacity: 0.5;
  cursor: pointer;
  transition: color 0.18s ease, background-color 0.18s ease, box-shadow 0.18s ease, opacity 0.18s ease;
}

.theme-toggle:hover,
.theme-toggle:focus-visible {
  color: #3f8f61;
  background: rgba(255, 255, 255, 0.76);
  box-shadow: 0 2px 9px rgba(38, 50, 66, 0.1);
  opacity: 0.95;
}

.theme-toggle:focus-visible {
  outline: 2px solid rgba(64, 158, 255, 0.5);
  outline-offset: 2px;
}

.theme-toggle svg {
  width: 19px;
  height: 19px;
  stroke: currentColor;
  stroke-width: 1.6;
  stroke-linecap: round;
  stroke-linejoin: round;
}

:global(html[data-theme='dark']) .theme-toggle {
  color: #b7c1cc;
  opacity: 0.62;
}

:global(html[data-theme='dark']) .theme-toggle:hover,
:global(html[data-theme='dark']) .theme-toggle:focus-visible {
  color: #ffd27a;
  background: rgba(34, 43, 54, 0.86);
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.32);
}

@media (max-width: 760px) {
  .theme-toggle {
    bottom: 11px;
    left: 52px;
    width: 34px;
    height: 34px;
  }

  .theme-toggle svg {
    width: 18px;
    height: 18px;
  }
}
</style>
