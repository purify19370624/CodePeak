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
        <h1 class="hero-headline">开启你的<span>编程</span>之旅</h1>
        <p class="hero-subtitle">在线刷题 · 智能评测 · 助力成长</p>
        <ul class="hero-features" aria-label="CodeLeap 学习功能">
          <li>
            <span class="hero-feature-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24" fill="none">
                <path d="m13.2 2.8-7 10h5.3l-.8 8.4 7.1-10.4h-5.4z" fill="currentColor" />
              </svg>
            </span>
            <span class="hero-feature-copy">
              <strong>海量题库</strong>
              <small>覆盖多种算法与数据结构</small>
            </span>
          </li>
          <li>
            <span class="hero-feature-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24" fill="none">
                <path d="M5 19v-6h3v6zm5.5 0V9h3v10zm5.5 0V4h3v15z" fill="currentColor" />
              </svg>
            </span>
            <span class="hero-feature-copy">
              <strong>智能评测</strong>
              <small>即时反馈，精准分析</small>
            </span>
          </li>
          <li>
            <span class="hero-feature-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24" fill="none">
                <path d="M7 4h10v3h3v2c0 2.6-1.8 4.7-4.1 5.2A5 5 0 0 1 13 17v2h3v2H8v-2h3v-2.8a5 5 0 0 1-2.9-2.8C5.8 13.7 4 11.6 4 9V7h3zm0 5V9H6c0 1.2.4 2.1 1 2.7zm10 0c.6-.6 1-1.5 1-2.7h-1z" fill="currentColor" />
              </svg>
            </span>
            <span class="hero-feature-copy">
              <strong>学习成长</strong>
              <small>记录进步，见证成长</small>
            </span>
          </li>
        </ul>
      </div>
      <img class="hero-visual" :src="heroIllustration" alt="" aria-hidden="true" />
    </aside>

    <main class="auth-form-side">
      <div class="auth-form-wrap" :class="{ 'auth-form-wide': wide }">
        <h2>{{ title }}</h2>
        <p class="form-description">{{ description }}</p>
        <slot />
      </div>
    </main>
  </div>
</template>

<script setup>
import heroIllustration from '../assets/login-coding-journey.webp'

defineProps({
  title: { type: String, required: true },
  description: { type: String, required: true },
  wide: { type: Boolean, default: false },
})
</script>

<style scoped>
.auth-shell {
  position: relative;
  display: grid;
  min-height: 100dvh;
  grid-template-columns: minmax(0, 1.08fr) minmax(440px, 0.92fr);
  overflow: hidden;
  isolation: isolate;
  background:
    radial-gradient(circle at 14% 18%, rgba(124, 191, 255, 0.24), transparent 34%),
    radial-gradient(circle at 88% 76%, rgba(85, 173, 255, 0.2), transparent 36%),
    linear-gradient(112deg, #d5eaff 0%, #e9f6ff 46%, #d9edff 74%, #e5f3ff 100%);
}

.auth-shell::before {
  position: absolute;
  z-index: 0;
  left: 27%;
  bottom: -38%;
  width: 58%;
  aspect-ratio: 1.55;
  border: 1px solid rgba(255, 255, 255, 0.58);
  border-radius: 50%;
  background: radial-gradient(ellipse, rgba(82, 167, 255, 0.18) 0%, rgba(121, 195, 255, 0.1) 48%, transparent 72%);
  box-shadow: 0 0 0 42px rgba(255, 255, 255, 0.08);
  content: '';
  pointer-events: none;
  transform: rotate(-9deg);
}

.auth-shell > :where(.auth-showcase, .auth-form-side) {
  position: relative;
  z-index: 1;
}

.auth-showcase {
  display: flex;
  min-height: 100dvh;
  padding: 44px clamp(42px, 5vw, 78px) 0;
  overflow: hidden;
  flex-direction: column;
  color: #102a56;
}

.auth-showcase::before {
  position: absolute;
  inset: 0;
  background: radial-gradient(circle at 12% 68%, rgba(255, 255, 255, 0.52), transparent 38%);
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
  color: #102a56;
}

.brand-mark {
  display: grid;
  width: 36px;
  height: 36px;
  place-items: center;
  border-radius: 12px;
  color: #fff;
  background: linear-gradient(145deg, #1689f7 0%, #36b8ff 100%);
  box-shadow: 0 9px 20px -8px rgba(18, 126, 234, 0.72);
}

.brand-mark svg {
  width: 23px;
  height: 23px;
}

.auth-brand strong {
  font-size: 22px;
  font-weight: 800;
  letter-spacing: -0.035em;
}

.showcase-main {
  width: min(100%, 560px);
  margin: clamp(48px, 8vh, 88px) 0 0;
}

.hero-headline {
  max-width: 520px;
  margin: 0 0 14px;
  color: #102a56;
  font-size: clamp(42px, 4.3vw, 62px);
  font-weight: 850;
  letter-spacing: -0.055em;
  line-height: 1.12;
}

.hero-headline span {
  color: #1687ef;
}

.hero-subtitle {
  margin: 0;
  color: #657b9e;
  font-size: clamp(14px, 1.35vw, 18px);
  letter-spacing: 0.08em;
  line-height: 1.7;
}

.hero-features {
  display: grid;
  max-width: 350px;
  margin: 32px 0 0;
  padding: 0;
  gap: 16px;
  list-style: none;
}

.hero-features li {
  display: grid;
  grid-template-columns: 50px minmax(0, 1fr);
  align-items: center;
  gap: 13px;
}

.hero-feature-icon {
  display: grid;
  width: 50px;
  height: 50px;
  place-items: center;
  border: 1px solid rgba(255, 255, 255, 0.75);
  border-radius: 50%;
  color: #1687ef;
  background: rgba(226, 242, 255, 0.82);
  box-shadow: 0 8px 20px -10px rgba(26, 125, 226, 0.55);
}

.hero-feature-icon svg {
  width: 25px;
  height: 25px;
}

.hero-feature-copy {
  display: grid;
  gap: 2px;
}

.hero-feature-copy strong {
  color: #19345f;
  font-size: 15px;
  font-weight: 750;
}

.hero-feature-copy small {
  color: #6c82a5;
  font-size: 12px;
}

.auth-showcase > .hero-visual {
  position: absolute;
  z-index: 0;
  right: 0;
  bottom: -1%;
  left: 0;
  width: 100%;
  max-width: none;
  -webkit-mask-image:
    linear-gradient(to bottom, transparent 0%, #000 18%, #000 100%),
    linear-gradient(to right, #000 0%, #000 74%, transparent 100%);
  -webkit-mask-composite: source-in;
  mask-image:
    linear-gradient(to bottom, transparent 0%, #000 18%, #000 100%),
    linear-gradient(to right, #000 0%, #000 74%, transparent 100%);
  mask-composite: intersect;
  user-select: none;
  pointer-events: none;
}

.auth-form-side {
  display: flex;
  width: 100%;
  min-height: 100dvh;
  padding: 36px clamp(28px, 4vw, 64px);
  align-items: center;
  justify-content: center;
  flex-direction: column;
  background: radial-gradient(circle at 56% 48%, rgba(255, 255, 255, 0.3), transparent 46%);
}

.auth-form-wrap {
  width: min(100%, 390px);
  padding: 34px 36px 30px;
  border: 5px solid #fff;
  border-radius: 40px;
  background: linear-gradient(145deg, rgba(248, 252, 255, 0.96) 0%, rgba(226, 243, 255, 0.94) 100%);
  box-shadow:
    rgba(103, 171, 218, 0.72) 0 30px 48px -24px,
    0 12px 28px rgba(55, 128, 168, 0.14);
}

.auth-form-wrap.auth-form-wide {
  width: min(100%, 440px);
}

.auth-form-wrap h2 {
  margin: 0 0 8px;
  color: #1089d3;
  font-size: 30px;
  font-weight: 850;
  letter-spacing: -0.035em;
  line-height: 1.25;
  text-align: center;
}

.form-description {
  margin: 0 0 22px;
  color: #8997a8;
  font-size: 12px;
  line-height: 1.6;
  text-align: center;
}

.auth-form-wrap :deep(.auth-form .el-form-item) {
  margin-bottom: 18px;
}

.auth-form-wrap :deep(.auth-form .el-form-item__label) {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
}

.auth-form-wrap :deep(.auth-form .el-input__wrapper) {
  min-height: 50px;
  padding: 0 18px;
  border: 2px solid transparent;
  border-radius: 18px;
  background: #fff;
  box-shadow: #cff0ff 0 10px 10px -5px;
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}

.auth-form-wrap :deep(.auth-form .el-input__wrapper.is-focus) {
  border-color: #12b1d1;
  box-shadow: rgba(18, 177, 209, 0.16) 0 10px 16px -7px;
}

.auth-form-wrap :deep(.auth-form .el-input__inner) {
  color: #2c3f50;
  font-size: 14px;
}

.auth-form-wrap :deep(.auth-form .el-input__inner::placeholder) {
  color: #a8afb8;
}

.auth-form-wrap :deep(.auth-form .el-form-item.is-error .el-input__wrapper) {
  border-color: #ef7772;
  box-shadow: rgba(239, 119, 114, 0.16) 0 10px 16px -7px;
}

.auth-form-wrap :deep(.code-row) {
  display: grid;
  width: 100%;
  grid-template-columns: minmax(0, 1fr) 118px;
  gap: 8px;
}

.auth-form-wrap :deep(.send-code-button) {
  min-height: 50px;
  border: 2px solid transparent;
  border-radius: 18px;
  color: #1089d3;
  background: #fff;
  box-shadow: #cff0ff 0 10px 10px -5px;
  font-size: 12px;
  font-weight: 700;
  cursor: pointer;
  transition: transform 0.18s ease, border-color 0.18s ease, color 0.18s ease;
}

.auth-form-wrap :deep(.send-code-button:hover:not(:disabled)) {
  border-color: #12b1d1;
  color: #087ebf;
  transform: translateY(-1px);
}

.auth-form-wrap :deep(.send-code-button:disabled) {
  cursor: default;
  opacity: 0.58;
}

.auth-form-wrap :deep(.submit-button) {
  width: 100%;
  height: 50px;
  margin-top: 4px;
  border: 0;
  border-radius: 20px;
  color: #fff !important;
  background: linear-gradient(45deg, #1089d3 0%, #12b1d1 100%) !important;
  box-shadow: rgba(133, 189, 215, 0.88) 0 20px 12px -15px;
  font-size: 15px;
  font-weight: 750;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.auth-form-wrap :deep(.submit-button:hover) {
  transform: scale(1.025);
  box-shadow: rgba(133, 189, 215, 0.88) 0 23px 12px -20px;
}

.auth-form-wrap :deep(.submit-button:active) {
  transform: scale(0.97);
  box-shadow: rgba(133, 189, 215, 0.88) 0 15px 10px -10px;
}

.auth-form-wrap :deep(.form-switch) {
  display: flex;
  margin-top: 20px;
  padding-top: 17px;
  align-items: center;
  justify-content: center;
  gap: 5px;
  border-top: 1px solid #e1edf5;
  color: #8b9bab;
  font-size: 12px;
}

.auth-form-wrap :deep(.form-switch a) {
  color: #1089d3;
  font-weight: 700;
}

.auth-form-wrap :deep(.form-switch a:hover) {
  text-decoration: underline;
}

@media (max-width: 1100px) and (min-width: 901px) {
  .auth-shell {
    grid-template-columns: minmax(0, 0.98fr) minmax(420px, 1.02fr);
  }

  .auth-showcase {
    padding-inline: 36px;
  }

  .hero-headline {
    font-size: 43px;
  }

  .auth-form-wrap {
    padding-inline: 30px;
  }
}

@media (max-width: 900px) {
  .auth-shell {
    display: block;
    min-height: 100dvh;
    overflow: hidden;
  }

  .auth-showcase {
    min-height: 210px;
    padding: 22px 24px 30px;
  }

  .auth-brand strong {
    font-size: 19px;
  }

  .showcase-main {
    width: min(100%, 350px);
    margin: 28px 0 0;
  }

  .hero-headline {
    margin-bottom: 7px;
    font-size: 31px;
  }

  .hero-subtitle {
    font-size: 12px;
  }

  .hero-features {
    display: none;
  }

  .auth-showcase > .hero-visual {
    right: -62px;
    bottom: -105px;
    left: auto;
    width: 305px;
    opacity: 0.38;
  }

  .auth-form-side {
    min-height: auto;
    padding: 0 18px 32px;
    align-items: flex-start;
  }

  .auth-form-wrap {
    position: relative;
    z-index: 2;
    margin: -24px auto 0;
  }
}

@media (max-width: 600px) {
  .auth-form-wrap,
  .auth-form-wrap.auth-form-wide {
    width: min(100%, 366px);
    padding: 29px 22px 25px;
    border-width: 4px;
    border-radius: 32px;
  }

  .auth-form-wrap h2 {
    font-size: 27px;
  }
}
</style>
