<template>
    <div class="page-container">
        <Cesium2DMap @ready="onMapReady" />
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import Cesium2DMap from '@/components/CesiumMap/CesiumWMMap.vue'
import { union } from '@turf/turf'
import type { FeatureCollection, MultiPolygon, Polygon } from 'geojson'
import { initCesiumBase } from '@/utils/cesium'
import '@/components/Common/draggable-modal.css'

let viewer: Cesium.Viewer

const onMapReady = async (cesiumViewer: Cesium.Viewer) => {
    viewer = cesiumViewer

    initCesiumBase(viewer, {
        destination: { lng: 118.4, lat: 35.29, height: 350000 },
    })
    await loadLinyiBoundary(cesiumViewer)
}

const loadLinyiBoundary = async (mapViewer: Cesium.Viewer) => {
    const response = await fetch('/cesium/LinYiGeojson/371300.geojson')
    const districts = await response.json() as FeatureCollection<Polygon | MultiPolygon>
    const stroke = Cesium.Color.fromCssColorString('#64e4ff').withAlpha(0.96)
    const source = await Cesium.GeoJsonDataSource.load(districts)
    if (mapViewer.isDestroyed()) return

    for (const entity of source.entities.values) {
        const polygon = entity.polygon
        const positions = polygon?.hierarchy?.getValue(mapViewer.clock.currentTime)?.positions
        if (!polygon || !positions?.length) continue
        polygon.fill = new Cesium.ConstantProperty(false)
        polygon.outline = new Cesium.ConstantProperty(false)
        entity.polyline = new Cesium.PolylineGraphics({
            positions: [...positions, positions[0]],
            width: 2,
            material: stroke,
        })
    }

    const city = union(districts)?.geometry
    const polygons = city?.type === 'Polygon' ? [city.coordinates] : city?.coordinates ?? []
    for (const [outerRing] of polygons) {
        if (!outerRing?.length) continue
        source.entities.add({
            polyline: {
                positions: Cesium.Cartesian3.fromDegreesArray(outerRing.flat()),
                width: 6,
                material: stroke,
            },
        })
    }

    await mapViewer.dataSources.add(source)
}

</script>
<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>
