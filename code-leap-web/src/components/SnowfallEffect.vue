<template>
  <canvas ref="canvasRef" class="snowfall-canvas" aria-hidden="true" />
  <button
    class="snowfall-toggle"
    :class="{ 'is-paused': !snowEnabled }"
    type="button"
    :aria-pressed="snowEnabled"
    :aria-label="snowEnabled ? '停止飘雪' : '开始飘雪'"
    :title="snowEnabled ? '停止飘雪' : '开始飘雪'"
    @click="toggleSnowfall"
  >
    <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d="M12 2.5v19M3.8 7.25l16.4 9.5M20.2 7.25 3.8 16.75" />
      <path d="m9.2 4.7 2.8 2.8 2.8-2.8M9.2 19.3l2.8-2.8 2.8 2.8M4.3 10.2l3.5-1 .5-3.7M19.7 13.8l-3.5 1-.5 3.7M19.7 10.2l-3.5-1-.5-3.7M4.3 13.8l3.5 1 .5 3.7" />
      <path v-if="!snowEnabled" class="snowfall-toggle-slash" d="m4.5 4.5 15 15" />
    </svg>
  </button>
</template>

<script setup>
import { onMounted, onUnmounted, ref } from 'vue'

const canvasRef = ref(null)
const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)')
let context = null
let particles = []
let animationFrame = 0
let viewportWidth = 0
let viewportHeight = 0
let lastFrame = 0
let resizeTimer = 0
let started = false
const snowEnabled = ref(!window.matchMedia?.('(prefers-reduced-motion: reduce)')?.matches)

function random(min, max) {
  return min + Math.random() * (max - min)
}

function createParticle(initial = false) {
  const depth = Math.random()
  return {
    x: random(-20, viewportWidth + 20),
    y: initial ? random(-20, viewportHeight + 20) : random(-80, -12),
    radius: random(0.75, 1.5 + depth * 1.05),
    speedY: random(28, 52) * (0.65 + depth * 0.8),
    speedX: random(-4, 4),
    sway: random(3, 8) * (0.65 + depth * 0.55),
    swaySpeed: random(0.0013, 0.0026),
    phase: random(0, Math.PI * 2),
    alpha: random(0.2, 0.48) * (0.85 + depth * 0.28),
  }
}

function resizeCanvas() {
  const canvas = canvasRef.value
  if (!canvas) return
  const previousWidth = viewportWidth || window.innerWidth
  const previousHeight = viewportHeight || Math.max(1, window.innerHeight - 50)
  viewportWidth = window.innerWidth
  viewportHeight = Math.max(1, window.innerHeight - 50)
  const pixelRatio = Math.min(window.devicePixelRatio || 1, 2)
  canvas.width = Math.round(viewportWidth * pixelRatio)
  canvas.height = Math.round(viewportHeight * pixelRatio)
  canvas.style.width = `${viewportWidth}px`
  canvas.style.height = `${viewportHeight}px`
  context = canvas.getContext('2d')
  context?.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0)

  const count = Math.min(72, Math.max(24, Math.floor((viewportWidth * viewportHeight) / 28000)))
  if (particles.length > count) particles.length = count
  while (particles.length < count) particles.push(createParticle(true))
  particles.forEach((particle) => {
    particle.x = Math.min(viewportWidth + 20, Math.max(-20, particle.x * (viewportWidth / previousWidth)))
    particle.y = Math.min(viewportHeight + 20, particle.y * (viewportHeight / previousHeight))
  })
}

function draw(now = 0) {
  if (!context) return
  const elapsed = Math.min(40, lastFrame ? now - lastFrame : 16.67)
  const seconds = elapsed / 1000
  lastFrame = now
  context.clearRect(0, 0, viewportWidth, viewportHeight)
  if (!snowEnabled.value) return

  for (const particle of particles) {
    if (!reduceMotion?.matches) {
      particle.phase += particle.swaySpeed * elapsed
      particle.y += particle.speedY * seconds
      particle.x += (particle.speedX + Math.sin(particle.phase) * particle.sway) * seconds
      if (particle.y > viewportHeight + 14) {
        Object.assign(particle, createParticle())
      }
      if (particle.x < -28) particle.x = viewportWidth + 20
      if (particle.x > viewportWidth + 28) particle.x = -20
    }

    const { x, y, radius, alpha } = particle
    context.beginPath()
    context.fillStyle = `rgba(119, 151, 191, ${alpha * 0.16})`
    context.arc(x, y, radius * 2.6, 0, Math.PI * 2)
    context.fill()

    context.beginPath()
    context.fillStyle = `rgba(112, 143, 181, ${alpha})`
    context.arc(x, y, radius, 0, Math.PI * 2)
    context.fill()
  }
}

function frame(now) {
  draw(now)
  animationFrame = window.requestAnimationFrame(frame)
}

function start() {
  if (started || document.hidden || reduceMotion?.matches || !snowEnabled.value) return
  started = true
  lastFrame = 0
  animationFrame = window.requestAnimationFrame(frame)
}

function stop() {
  started = false
  window.cancelAnimationFrame(animationFrame)
  animationFrame = 0
}

function onVisibilityChange() {
  if (document.hidden) stop()
  else start()
}

function onMotionChange() {
  lastFrame = 0
  if (reduceMotion?.matches || !snowEnabled.value) stop()
  draw()
  if (!reduceMotion?.matches && snowEnabled.value) start()
}

function toggleSnowfall() {
  snowEnabled.value = !snowEnabled.value
  lastFrame = 0
  if (snowEnabled.value) {
    draw()
    start()
  } else {
    stop()
    draw()
  }
}

function onResize() {
  window.clearTimeout(resizeTimer)
  resizeTimer = window.setTimeout(() => {
    resizeCanvas()
    draw()
  }, 80)
}

onMounted(() => {
  resizeCanvas()
  draw()
  start()
  window.addEventListener('resize', onResize)
  document.addEventListener('visibilitychange', onVisibilityChange)
  reduceMotion?.addEventListener?.('change', onMotionChange)
})

onUnmounted(() => {
  stop()
  window.clearTimeout(resizeTimer)
  window.removeEventListener('resize', onResize)
  document.removeEventListener('visibilitychange', onVisibilityChange)
  reduceMotion?.removeEventListener?.('change', onMotionChange)
})
</script>

<style scoped>
.snowfall-canvas {
  position: fixed;
  z-index: 1;
  top: var(--cl-header-height);
  left: 0;
  width: 100vw;
  height: calc(100vh - var(--cl-header-height));
  pointer-events: none;
}

.snowfall-toggle {
  position: fixed;
  z-index: 25;
  bottom: 16px;
  left: 18px;
  display: inline-flex;
  width: 36px;
  height: 36px;
  padding: 0;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 50%;
  color: #68737f;
  background: transparent;
  box-shadow: none;
  opacity: 0.38;
  cursor: pointer;
  transition: color 0.18s ease, background-color 0.18s ease, box-shadow 0.18s ease, opacity 0.18s ease;
}

.snowfall-toggle.is-paused {
  opacity: 0.58;
}

.snowfall-toggle:hover,
.snowfall-toggle:focus-visible {
  color: #4f5b68;
  background: rgba(255, 255, 255, 0.76);
  box-shadow: 0 2px 9px rgba(38, 50, 66, 0.1);
  opacity: 0.9;
}

.snowfall-toggle:focus-visible {
  outline: 2px solid rgba(64, 158, 255, 0.5);
  outline-offset: 2px;
}

.snowfall-toggle svg {
  width: 19px;
  height: 19px;
  stroke: currentColor;
  stroke-width: 1.6;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.snowfall-toggle-slash {
  stroke-width: 1.9;
}

@media (max-width: 760px) {
  .snowfall-canvas {
    opacity: 0.78;
  }

  .snowfall-toggle {
    bottom: 11px;
    left: 11px;
    width: 34px;
    height: 34px;
    opacity: 0.5;
  }

  .snowfall-toggle svg {
    width: 18px;
    height: 18px;
  }
}
</style>
