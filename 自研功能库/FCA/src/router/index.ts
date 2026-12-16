import { createRouter, createWebHistory } from 'vue-router'
import HomePage from '../views/index.vue'
import CesiumHome from '../views/cesium/index.vue'
import ThreeHome from '../views/three/index.vue'
import CesiumFeature from '../views/CesiumFeature.vue'
import ThreeFeature from '../views/ThreeFeature.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'home', component: HomePage },
    { path: '/cesium', name: 'cesium', component: CesiumHome },
    { path: '/three', name: 'three', component: ThreeHome },
    {
      path: '/cesium/layer/default-imagery',
      name: 'cesium-default-imagery',
      component: () => import('../views/cesium/layer/default-imagery.vue'),
    },
    {
      path: '/cesium/layer/default-terrain',
      name: 'cesium-default-terrain',
      component: () => import('../views/cesium/layer/default-terrain.vue'),
    },
    {
      path: '/cesium/layer/default-osm',
      name: 'cesium-default-osm',
      component: () => import('../views/cesium/layer/default-osm.vue'),
    },
    {
      path: '/cesium/layer/tianditu',
      name: 'cesium-tianditu',
      component: () => import('../views/cesium/layer/tianditu.vue'),
    },
    {
      path: '/cesium/layer/gaode',
      name: 'cesium-gaode',
      component: () => import('../views/cesium/layer/gaode.vue'),
    },
    { path: '/cesium/:category/:feature', name: 'cesium-feature', component: CesiumFeature },
    { path: '/three/:category/:feature', name: 'three-feature', component: ThreeFeature },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

export default router
