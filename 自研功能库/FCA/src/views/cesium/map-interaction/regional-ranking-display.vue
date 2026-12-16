<template>
    <div class="page-container">
        <Cesium2DMap @ready="onMapReady" />
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import type { FeatureCollection, MultiPolygon, Polygon } from 'geojson'
import Cesium2DMap from '@/components/CesiumMap/CesiumWMMap.vue'
import { initCesiumBase } from '@/utils/cesium'

const townshipBoundaryHeight = 220000
const districtCodes = [
    '371302', '371311', '371312', '371321', '371322', '371323',
    '371324', '371325', '371326', '371327', '371328', '371329',
]
const districtStroke = Cesium.Color.fromCssColorString('#64e4ff').withAlpha(0.96)
const townshipStroke = Cesium.Color.fromCssColorString('#77c8f4').withAlpha(1)
let viewer: Cesium.Viewer

const onMapReady = async (cesiumViewer: Cesium.Viewer) => {
    viewer = cesiumViewer
    initCesiumBase(viewer, {
        destination: { lng: 118.4, lat: 35.29, height: 500000 },

    })

    const cityData = await fetch('/cesium/LinYiGeojson/371300.geojson').then(response => response.json()) as FeatureCollection<Polygon | MultiPolygon>
    const districtSource = await loadBoundary(cityData, 5, districtStroke)

    await viewer.dataSources.add(districtSource)

    const townshipSources: Cesium.GeoJsonDataSource[] = []
    for (const code of districtCodes) {
        const data = await fetch(`/cesium/LinYiGeojson/${code}.geojson`).then(response => response.json()) as FeatureCollection<Polygon | MultiPolygon>
        const source = await loadBoundary(data, 1.5, townshipStroke)
        source.show = false
        townshipSources.push(source)
        await viewer.dataSources.add(source)
    }

    let showTownships = false
    const updateTownshipVisibility = () => {
        const shouldShow = viewer.camera.positionCartographic.height <= townshipBoundaryHeight
        if (showTownships === shouldShow) return
        showTownships = shouldShow
        townshipSources.forEach(source => { source.show = shouldShow })
    }
    viewer.scene.preRender.addEventListener(updateTownshipVisibility)
    updateTownshipVisibility()
}

const loadBoundary = async (
    data: FeatureCollection<Polygon | MultiPolygon>,
    width: number,
    material: Cesium.MaterialProperty | Cesium.Color,
) => {
    const source = await Cesium.GeoJsonDataSource.load(data, { fill: Cesium.Color.TRANSPARENT })
    for (const entity of source.entities.values) {
        const polygon = entity.polygon
        const positions = polygon?.hierarchy?.getValue(viewer.clock.currentTime)?.positions
        if (!polygon || !positions?.length) continue
        polygon.outline = new Cesium.ConstantProperty(false)
        entity.polyline = new Cesium.PolylineGraphics({
            positions: [...positions, positions[0]],
            width,
            material,
        })
    }
    return source
}
</script>

<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>
