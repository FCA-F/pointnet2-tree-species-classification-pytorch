<template>
  <component v-if="featureComponent" :is="featureComponent" />
  <section v-else class="feature-pending" role="status">
    <p class="eyebrow">FEATURE PAGE</p>
    <h1>{{ featureTitle }}</h1>
    <p>该功能对应的页面文件尚未找到。</p>
  </section>
</template>

<script setup lang="ts">
import { computed, defineAsyncComponent, type Component } from 'vue'
import { useRoute } from 'vue-router'
import { sections } from './three/cards'

const route = useRoute()
const featureModules = import.meta.glob<{ default: Component }>('./three/**/*.vue')
const rapierReady = import('@dimforge/rapier3d').then(({ default: RAPIER }) => RAPIER.init())

const categoryName = computed(() => String(route.params.category ?? ''))
const featureName = computed(() => String(route.params.feature ?? ''))
const featureTitle = computed(() => {
  const category = sections.find((section) => section.name === categoryName.value)
  return category?.items.find((item) => item.name === featureName.value)?.title ?? 'Three 功能'
})
const featureComponent = computed(() => {
  const modulePath = `./three/${categoryName.value}/${featureName.value}.vue`
  const loader = featureModules[modulePath]
  return loader
    ? defineAsyncComponent(async () => {
        if (
          categoryName.value === 'simulation'
          || categoryName.value === 'control'
          || (categoryName.value === 'aaa' && ['test1', 'test2'].includes(featureName.value))
        ) {
          await rapierReady
        }
        return loader()
      })
    : null
})
</script>
