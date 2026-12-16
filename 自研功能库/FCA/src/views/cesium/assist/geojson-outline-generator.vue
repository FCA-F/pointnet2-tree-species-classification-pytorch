<template>
    <div class="page-container">
        <CesiumMap @ready="onMapReady" />
        <DraggableModal title="GeoJSON轮廓生成器">
            <input ref="fileInput" class="file-input" type="file"
                accept=".geojson,.json,application/geo+json,application/json" @change="onFileChange" />
            <div class="row">
                <el-button type="primary" @click="openFilePicker" class="button">导入 GeoJSON</el-button>
                <el-button type="success" :disabled="!outlineFeature" @click="exportOutline"
                    class="button">导出外轮廓</el-button>
            </div>
            <div class="long-label">{{ fileName || '尚未导入 GeoJSON' }}</div>
        </DraggableModal>
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import { ref, onBeforeUnmount } from 'vue'
import { union } from '@turf/turf'
import type { Feature, FeatureCollection, GeoJSON, LineString, MultiLineString, MultiPolygon, Polygon, Position } from 'geojson'
import { ElMessage } from 'element-plus'
import CesiumMap from '@/components/CesiumMap/CesiumMap.vue'
import DraggableModal from '@/components/Common/draggable-modal.vue'
import { initCesiumBase } from '@/utils/cesium'
import '@/components/Common/draggable-modal.css'

const fileInput = ref<HTMLInputElement>()
const fileName = ref('')
const outlineFeature = ref<Feature<Polygon | MultiPolygon> | null>(null)
let viewer: Cesium.Viewer | undefined
let geoJsonSource: Cesium.GeoJsonDataSource | undefined

function openFilePicker() {
    fileInput.value?.click()
}

function getPolygonFeatures(geojson: GeoJSON): FeatureCollection<Polygon | MultiPolygon> {
    const features: Feature<Polygon | MultiPolygon>[] = []
    if (geojson.type === 'FeatureCollection') {
        for (const feature of geojson.features) {
            if (feature.geometry?.type === 'Polygon' || feature.geometry?.type === 'MultiPolygon') {
                features.push(feature as Feature<Polygon | MultiPolygon>)
            }
        }
    } else if (geojson.type === 'Feature') {
        if (geojson.geometry?.type === 'Polygon' || geojson.geometry?.type === 'MultiPolygon') {
            features.push(geojson as Feature<Polygon | MultiPolygon>)
        }
    } else if (geojson.type === 'Polygon' || geojson.type === 'MultiPolygon') {
        features.push({ type: 'Feature', properties: {}, geometry: geojson })
    }
    return { type: 'FeatureCollection', features }
}

function drawOuterOutline(source: Cesium.GeoJsonDataSource, feature: Feature<Polygon | MultiPolygon>) {
    const polygons = feature.geometry.type === 'Polygon'
        ? [feature.geometry.coordinates]
        : feature.geometry.coordinates

    for (const polygon of polygons) {
        const outerRing = polygon[0]
        if (!outerRing?.length) continue
        source.entities.add({
            name: 'GeoJSON外轮廓',
            polyline: {
                positions: Cesium.Cartesian3.fromDegreesArray(outerRing.flat()),
                width: 4,
                material: Cesium.Color.RED,
                clampToGround: true,
            },
        })
    }
}

async function onFileChange(event: Event) {
    const input = event.target as HTMLInputElement
    const file = input.files?.[0]
    if (!file || !viewer) return

    try {
        const geojson = JSON.parse(await file.text()) as GeoJSON
        const polygons = getPolygonFeatures(geojson)
        if (!polygons.features.length) {
            ElMessage.warning('GeoJSON中没有可提取外轮廓的面要素')
            return
        }

        const merged = polygons.features.length === 1 ? polygons.features[0]! : union(polygons)
        if (!merged) {
            ElMessage.warning('未能生成GeoJSON外轮廓')
            return
        }

        const nextSource = await Cesium.GeoJsonDataSource.load(geojson, {
            fill: Cesium.Color.TRANSPARENT,
            stroke: Cesium.Color.fromCssColorString('#64e4ff'),
            strokeWidth: 2,
        })
        if (viewer.isDestroyed()) return

        for (const entity of nextSource.entities.values) {
            const polygon = entity.polygon
            const positions = polygon?.hierarchy?.getValue(viewer.clock.currentTime)?.positions
            if (!polygon || !positions?.length) continue
            polygon.fill = new Cesium.ConstantProperty(false)
            polygon.outline = new Cesium.ConstantProperty(false)
            entity.polyline = new Cesium.PolylineGraphics({
                positions: [...positions, positions[0]!],
                width: 2,
                material: Cesium.Color.fromCssColorString('#64e4ff'),
                clampToGround: true,
            })
        }
        drawOuterOutline(nextSource, merged)
        await viewer.dataSources.add(nextSource)
        if (geoJsonSource) await viewer.dataSources.remove(geoJsonSource, true)
        geoJsonSource = nextSource
        outlineFeature.value = merged
        fileName.value = file.name
        await viewer.flyTo(nextSource)
    } catch {
        ElMessage.error('GeoJSON导入失败，请检查文件格式和面要素数据')
    } finally {
        input.value = ''
    }
}

function exportOutline() {
    if (!outlineFeature.value) return

    const polygons = outlineFeature.value.geometry.type === 'Polygon'
        ? [outlineFeature.value.geometry.coordinates]
        : outlineFeature.value.geometry.coordinates
    const outerRings = polygons.map((polygon) => polygon[0]).filter((ring): ring is Position[] => !!ring?.length)
    const geometry: LineString | MultiLineString = outerRings.length === 1
        ? { type: 'LineString', coordinates: outerRings[0]! }
        : { type: 'MultiLineString', coordinates: outerRings }
    const lineFeature: Feature<LineString | MultiLineString> = {
        type: 'Feature',
        properties: outlineFeature.value.properties,
        geometry,
    }
    const output: FeatureCollection<LineString | MultiLineString> = {
        type: 'FeatureCollection',
        features: [lineFeature],
    }
    const blob = new Blob([JSON.stringify(output, null, 2)], { type: 'application/geo+json' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `${fileName.value.replace(/\.(geo)?json$/i, '') || 'outline'}-outline.geojson`
    link.click()
    URL.revokeObjectURL(url)
}

function onMapReady(cesiumViewer: Cesium.Viewer) {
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

.file-input {
    display: none;
}
</style>
