<template>
    <div class="page-container">
        <CesiumWMMap @ready="onMapReady" />
        <DraggableModal>

        </DraggableModal>
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import CesiumWMMap from '@/components/CesiumMap/CesiumWMMap.vue'
import DraggableModal from '@/components/Common/draggable-modal.vue'
import { initCesiumBase } from '@/utils/cesium'
import '@/components/Common/draggable-modal.css'

let viewer: Cesium.Viewer

const onMapReady = (cesiumViewer: Cesium.Viewer) => {
    viewer = cesiumViewer

    initCesiumBase(viewer, {
        destination: { lng: 118.4, lat: 35.29, height: 350000 }
    })
}

</script>
<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>
