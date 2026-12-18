<template>
  <div class="auth-shell">
    <aside class="auth-showcase">
      <router-link class="auth-brand" to="/" aria-label="CodeLeap 首页">
        <span class="brand-mark" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none">
            <path d="M8.4 7 3.8 12l4.6 5M15.6 7l4.6 5-4.6 5M13.7 5.5l-3.4 13" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </span>
        <strong>CodeLeap</strong>
      </router-link>

      <div class="showcase-main">
        <h1>在线刷题</h1>
        <p>选择题目、编写代码并查看判题结果。</p>
      </div>
    </aside>

    <main class="auth-form-side">
      <div class="auth-form-wrap">
        <h2>{{ title }}</h2>
        <p class="form-description">{{ description }}</p>
        <slot />
      </div>
    </main>
  </div>
</template>

<script setup>
defineProps({
  title: { type: String, required: true },
  description: { type: String, required: true },
})
</script>

<style scoped>
.auth-shell {
  display: grid;
  min-height: 100dvh;
  grid-template-columns: minmax(420px, 0.9fr) minmax(420px, 1.1fr);
  background: #fff;
}

.auth-showcase {
  position: relative;
  display: flex;
  min-height: 100dvh;
  padding: 42px clamp(36px, 5vw, 76px) 46px;
  overflow: hidden;
  flex-direction: column;
  color: #f6f1ea;
  background: linear-gradient(145deg, #1e2732 0%, #171e27 100%);
}

.auth-showcase::before {
  position: absolute;
  inset: 0;
  opacity: 0.12;
  background-image: linear-gradient(rgba(255, 255, 255, 0.13) 1px, transparent 1px), linear-gradient(90deg, rgba(255, 255, 255, 0.13) 1px, transparent 1px);
  background-size: 56px 56px;
  content: '';
  pointer-events: none;
}

.auth-showcase > * {
  position: relative;
  z-index: 1;
}

.auth-brand {
  display: inline-flex;
  width: fit-content;
  align-items: center;
  gap: 11px;
}

.brand-mark {
  display: grid;
  width: 36px;
  height: 36px;
  place-items: center;
  border-radius: 10px;
  color: #fff;
  background: var(--cl-accent);
}

.brand-mark svg {
  width: 23px;
  height: 23px;
}

.auth-brand strong {
  font-size: 18px;
  font-weight: 750;
  letter-spacing: -0.03em;
}

.showcase-main {
  margin: auto 0;
}

.showcase-main h1 {
  margin: 0 0 12px;
  color: #f8f6f2;
  font-size: clamp(36px, 4vw, 52px);
  font-weight: 720;
  letter-spacing: -0.045em;
  line-height: 1.1;
}

.showcase-main p {
  max-width: 420px;
  margin: 0;
  color: #b2bcc8;
  font-size: 15px;
  line-height: 1.7;
}

.auth-form-side {
  display: flex;
  min-height: 100dvh;
  padding: 40px clamp(28px, 6vw, 88px) 28px;
  flex-direction: column;
  background: #fff;
}

.auth-form-wrap {
  width: min(100%, 410px);
  margin: auto;
  padding: 34px 0;
}

.auth-form-wrap h2 {
  margin: 0 0 8px;
  color: #202630;
  font-size: clamp(27px, 3vw, 36px);
  font-weight: 730;
  letter-spacing: -0.04em;
  line-height: 1.2;
}

.form-description {
  margin: 0 0 26px;
  color: #6e7887;
  font-size: 13px;
  line-height: 1.7;
}

@media (max-width: 900px) {
  .auth-shell {
    display: block;
  }

  .auth-showcase {
    min-height: 0;
    padding: 26px 24px 24px;
  }

  .showcase-main {
    display: none;
  }

  .auth-form-side {
    min-height: auto;
    padding: 24px 24px 28px;
  }

  .auth-form-wrap {
    margin: 28px auto 34px;
    padding: 0;
  }
}
</style>
