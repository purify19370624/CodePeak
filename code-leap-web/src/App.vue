<template>
  <router-view />
</template>

<script setup>
import { watch } from 'vue'
import { useRoute } from 'vue-router'
import { applyThemeForRoute } from './composables/useTheme'

const route = useRoute()

watch(() => route.name, (name) => applyThemeForRoute(name), { immediate: true })
</script>
