<template>
  <section class="feature-pending" role="status">
    <p class="eyebrow">FEATURE PAGE</p>
    <h1>{{ featureTitle }}</h1>
    <p>此功能页面尚未迁入新项目。</p>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { sections as cesiumSections } from './cesium/cards'
import { sections as threeSections } from './three/cards'

const route = useRoute()
const featureTitle = computed(() => {
  const sections = route.path.startsWith('/cesium') ? cesiumSections : threeSections
  const categoryName = String(route.params.category ?? '')
  const featureName = String(route.params.feature ?? '')
  const category = sections.find((section) => section.name === categoryName)
  return category?.items.find((item) => item.name === featureName)?.title ?? '功能页面'
})
</script>
