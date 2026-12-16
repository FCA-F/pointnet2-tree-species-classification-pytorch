<template>
    <div class="page-container">
        <CesiumMap @ready="onMapReady" />
        <DraggableModal title="GeoJSON 查看器">
            <div class="row">
                <input ref="fileInput" class="file-input" type="file"
                    accept=".geojson,.json,application/geo+json,application/json" @change="onFileChange" />
                <el-button type="primary" @click="openFilePicker">导入 GeoJSON</el-button>

            </div>
            <div class="row">
                <div class="long-label">{{ fileName || '尚未导入 GeoJSON' }}</div>
            </div>
        </DraggableModal>
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import { onBeforeUnmount, ref } from 'vue'
import CesiumMap from '@/components/CesiumMap/CesiumMap.vue'
import DraggableModal from '@/components/Common/draggable-modal.vue'
import { initCesiumBase } from '@/utils/cesium'
import '@/components/Common/draggable-modal.css'

const fileInput = ref<HTMLInputElement>()
const fileName = ref('')
let viewer: Cesium.Viewer | undefined
let geoJsonSource: Cesium.GeoJsonDataSource | undefined

function openFilePicker() {
    fileInput.value?.click()
}

async function onFileChange(event: Event) {
    const input = event.target as HTMLInputElement
    const file = input.files?.[0]
    if (!file || !viewer) return

    const geojson = JSON.parse(await file.text())
    const nextSource = await Cesium.GeoJsonDataSource.load(geojson)
    await viewer.dataSources.add(nextSource)
    if (geoJsonSource) viewer.dataSources.remove(geoJsonSource, true)
    geoJsonSource = nextSource
    fileName.value = file.name
    await viewer.flyTo(nextSource)
    input.value = ''
}

const onMapReady = (cesiumViewer: Cesium.Viewer) => {
    viewer = cesiumViewer

    initCesiumBase(viewer, {
        destination: { lng: 114.40740, lat: 30.50721, height: 1000 },
        orientation: { heading: 185, pitch: -30, roll: 0 },
    })
}

onBeforeUnmount(() => {
    if (viewer && geoJsonSource && !viewer.isDestroyed()) {
        viewer.dataSources.remove(geoJsonSource, true)
    }
})
</script>

<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}

.panel-content {
    width: 230px;
}

.file-input {
    display: none;
}

.file-name {
    max-width: 230px;
    margin-top: 8px;
    overflow: hidden;
    color: #555;
    font-size: 12px;
    text-overflow: ellipsis;
    white-space: nowrap;
}
</style>