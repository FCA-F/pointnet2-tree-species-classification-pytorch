<template>
    <div class="page-container">
        <Cesium2DMap @ready="onMapReady" />
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import Cesium2DMap from '@/components/CesiumMap/CesiumWMMap.vue'
import { pointOnFeature, union } from '@turf/turf'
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
    const fill = Cesium.Color.fromCssColorString('#1687d4').withAlpha(0.08)
    const source = await Cesium.GeoJsonDataSource.load(districts, { fill })
    if (mapViewer.isDestroyed()) return

    for (const entity of source.entities.values) {
        const polygon = entity.polygon
        const positions = polygon?.hierarchy?.getValue(mapViewer.clock.currentTime)?.positions
        if (!polygon || !positions?.length) continue
        polygon.outline = new Cesium.ConstantProperty(false)
        entity.polyline = new Cesium.PolylineGraphics({
            positions: [...positions, positions[0]],
            width: 2,
            material: stroke,
        })
    }

    for (const district of districts.features) {
        const name = district.properties?.name
        if (!name) continue

        const [longitude, latitude] = pointOnFeature(district).geometry.coordinates
        source.entities.add({
            position: Cesium.Cartesian3.fromDegrees(longitude, latitude),
            label: {
                text: name,
                font: '18px sans-serif',
                fillColor: Cesium.Color.WHITE,
                outlineColor: Cesium.Color.fromCssColorString('#202631'),
                outlineWidth: 3,
                style: Cesium.LabelStyle.FILL_AND_OUTLINE,
                horizontalOrigin: Cesium.HorizontalOrigin.CENTER,
                verticalOrigin: Cesium.VerticalOrigin.CENTER,
                disableDepthTestDistance: Number.POSITIVE_INFINITY,
            },
        })
    }

    const city = union(districts)?.geometry
    const polygons = city?.type === 'Polygon' ? [city.coordinates] : city?.coordinates ?? []
    for (const [outerRing] of polygons) {
        if (!outerRing?.length) continue
        source.entities.add({
            polyline: {
                positions: Cesium.Cartesian3.fromDegreesArray(outerRing.flat()),
                width: 4,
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
