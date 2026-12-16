<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute } from 'vue-router'
import { Close, Setting } from '@element-plus/icons-vue'
import fcaLogo from './assets/logo/FCA.jpg'
import { sections as cesiumSections } from './views/cesium/cards'
import { sections as threeSections } from './views/three/cards'

const SHOW_CATEGORY_COUNTS_KEY = 'fca-show-category-counts'
const SHOW_CESIUM_ONLINE_NOTICE_KEY = 'fca-show-cesium-online-notice'
const showCategoryCounts = ref(localStorage.getItem(SHOW_CATEGORY_COUNTS_KEY) === 'true')
const showCesiumOnlineNotice = ref(localStorage.getItem(SHOW_CESIUM_ONLINE_NOTICE_KEY) !== 'false')
const settingsVisible = ref(false)

watch(showCategoryCounts, (show) => {
    localStorage.setItem(SHOW_CATEGORY_COUNTS_KEY, String(show))
})

watch(showCesiumOnlineNotice, (show) => {
    localStorage.setItem(SHOW_CESIUM_ONLINE_NOTICE_KEY, String(show))
})

const route = useRoute()
const activeModule = computed(() => {
    if (route.path.startsWith('/cesium')) return 'cesium'
    if (route.path.startsWith('/three')) return 'three'
    return 'home'
})
const sections = computed(() => activeModule.value === 'cesium' ? cesiumSections : threeSections)
const activeCategory = computed(() => String(route.params.category ?? ''))
const activeFeature = computed(() => String(route.params.feature ?? ''))
const expandedCategory = ref<string | null>(null)

watch(activeCategory, (category) => {
    if (category) expandedCategory.value = category
}, { immediate: true })

function toggleCategory(category: string) {
    expandedCategory.value = expandedCategory.value === category ? null : category
}
</script>

<template>
    <div class="app-shell">
        <header class="topbar">
            <RouterLink class="brand" to="/" aria-label="返回主页">
                <img class="brand-mark" :src="fcaLogo" alt="FCA" />
                <span class="brand-name">FCA</span>
            </RouterLink>

            <nav class="primary-nav" aria-label="主导航">
                <RouterLink :class="{ active: activeModule === 'home' }" to="/">主页</RouterLink>
                <RouterLink :class="{ active: activeModule === 'cesium' }" to="/cesium">Cesium</RouterLink>
                <RouterLink :class="{ active: activeModule === 'three' }" to="/three">Three</RouterLink>
            </nav>
            <el-tooltip content="设置" placement="bottom">
                <button class="settings-button" type="button" aria-label="设置" @click="settingsVisible = true">
                    <el-icon>
                        <Setting />
                    </el-icon>
                </button>
            </el-tooltip>
        </header>

        <el-dialog v-model="settingsVisible" width="min(680px, calc(100vw - 32px))" class="settings-dialog"
            :append-to-body="true" :show-close="false">
            <template #header>
                <div class="settings-dialog-header">
                    <div>
                        <h2>设置</h2>
                    </div>
                    <el-button class="settings-close" text aria-label="关闭设置" @click="settingsVisible = false">
                        <el-icon>
                            <Close />
                        </el-icon>
                    </el-button>
                </div>
            </template>
            <div class="settings-content">
                <div class="settings-section-heading">
                    <span>界面</span>
                    <span class="settings-section-rule"></span>
                </div>
                <div class="setting-row">
                    <div class="setting-copy">
                        <div class="setting-title">显示分类功能数量</div>
                        <div class="setting-description">在左侧分类名称旁显示该分类包含的功能数量</div>
                    </div>
                    <el-switch v-model="showCategoryCounts" />
                </div>
                <div class="setting-row">
                    <div class="setting-copy">
                        <div class="setting-title">显示 Cesium 线上环境提示</div>
                        <div class="setting-description">在 Cesium 主页提示部分依赖 GeoServer 等外部服务的功能可能受网络、跨域或服务权限影响</div>
                    </div>
                    <el-switch v-model="showCesiumOnlineNotice" />
                </div>
            </div>
            <template #footer>
                <div class="settings-dialog-footer">
                    <span>设置会自动保存在此浏览器中</span>
                    <el-button @click="settingsVisible = false">完成</el-button>
                </div>
            </template>
        </el-dialog>

        <div v-if="activeModule !== 'home'" class="module-layout">
            <aside class="module-sidebar">
                <div class="module-sidebar-heading">
                    <strong>{{ activeModule === 'cesium' ? 'Cesium' : 'Three' }}</strong>
                </div>
                <nav class="module-catalog" :aria-label="`${activeModule} 功能目录`">
                    <RouterLink class="catalog-category catalog-home" :class="{ selected: !activeCategory }"
                        :to="`/${activeModule}`">
                        <span class="catalog-marker"></span>
                        <span class="catalog-category-title">主页</span>
                    </RouterLink>
                    <section v-for="section in sections" :key="section.name" class="catalog-section">
                        <button class="catalog-category"
                            :class="{ selected: expandedCategory === section.name || activeCategory === section.name }"
                            type="button" :aria-expanded="expandedCategory === section.name"
                            @click="toggleCategory(section.name)">
                            <span class="catalog-marker"></span>
                            <span class="catalog-category-title">{{ section.title }}</span>
                            <span v-if="showCategoryCounts" class="catalog-count">{{ section.items.length }}</span>
                            <span class="catalog-chevron" :class="{ expanded: expandedCategory === section.name }"
                                aria-hidden="true"></span>
                        </button>
                        <div v-if="expandedCategory === section.name" class="catalog-features">
                            <RouterLink v-for="item in section.items" :key="item.name" class="catalog-feature"
                                :class="{ selected: activeCategory === section.name && activeFeature === item.name }"
                                :to="`/${activeModule}/${section.name}/${item.name}`">
                                {{ item.title }}
                            </RouterLink>
                        </div>
                    </section>
                </nav>
            </aside>
            <main class="module-content">
                <div v-if="activeModule === 'cesium' && route.path === '/cesium' && showCesiumOnlineNotice"
                    class="online-notice">
                    <span>* 线上浏览时，数据模块中依赖 GeoServer 等外部发布服务的功能可能受网络、跨域或服务权限影响。</span>
                </div>
                <RouterView />
            </main>
        </div>
        <RouterView v-else />
    </div>
</template>
