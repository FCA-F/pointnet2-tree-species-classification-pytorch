<template>
    <div class="page-container">
        <CesiumMap @ready="onMapReady" />
    </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount } from 'vue'
import * as Cesium from 'cesium'
import CesiumMap from '@/components/CesiumMap/CesiumMap.vue'
import { initCesiumBase } from '@/utils/cesium'
import '@/components/Common/draggable-modal.css'

let viewer: Cesium.Viewer
let removeRadarTick: (() => void) | undefined
const radarEntities: Cesium.Entity[] = []

type RadarSolidScanOptions = {
    position: [number, number]
    radius: number
    speed: number
}

const onMapReady = (cesiumViewer: Cesium.Viewer) => {
    viewer = cesiumViewer

    initCesiumBase(viewer, {
        destination: { lng: 80, lat: 15, height: 2000 },
    })

    addRadarSolidScan({
        position: [80, 15],
        radius: 650,
        speed: 1.2,
    })
}

const addRadarSolidScan = (options: RadarSolidScanOptions) => {
    const [centerLon, centerLat] = options.position
    let wallHeading = 0
    let wallPositions = calculatePane(centerLon, centerLat, options.radius, wallHeading)

    //半球
    const radarShell = viewer.entities.add({
        name: '立体雷达罩',
        position: Cesium.Cartesian3.fromDegrees(centerLon, centerLat, 0),
        ellipsoid: {
            radii: new Cesium.Cartesian3(options.radius, options.radius, options.radius),
            minimumCone: 0,
            maximumCone: Cesium.Math.PI_OVER_TWO,
            material: new Cesium.Color(0.12, 0.95, 0.22, 0.3),
            outline: true,
            outlineColor: new Cesium.Color(0.55, 1.0, 0.45, 0.6),
            outlineWidth: 1,
        },
    })
    //扫描面
    const radarWall = viewer.entities.add({
        name: '立体雷达扫描面',
        wall: {
            positions: new Cesium.CallbackProperty(() => {
                return Cesium.Cartesian3.fromDegreesArrayHeights(wallPositions)
            }, false),
            material: new Cesium.Color(0.45, 1.0, 0.36, 0.6),
        },
    })

    radarEntities.push(radarShell, radarWall)

    removeRadarTick = viewer.clock.onTick.addEventListener(() => {
        wallHeading = (wallHeading + options.speed) % 360
        wallPositions = calculatePane(centerLon, centerLat, options.radius, wallHeading)
    })
}
//计算扫描面的另一地面点
const calculatePane = (
    centerLon: number,
    centerLat: number,
    radius: number,
    heading: number,
) => {
    const center = Cesium.Cartesian3.fromDegrees(centerLon, centerLat)
    const transform = Cesium.Transforms.eastNorthUpToFixedFrame(center)
    const angle = Cesium.Math.toRadians(heading)
    const translation = Cesium.Cartesian3.fromElements(
        radius * Math.cos(angle),
        radius * Math.sin(angle),
        0,
    )
    const target = Cesium.Matrix4.multiplyByPoint(
        transform,//原点坐标
        translation,//平移
        new Cesium.Cartesian3(),
    )
    const cartographic = Cesium.Cartographic.fromCartesian(target)
    const targetLon = Cesium.Math.toDegrees(cartographic.longitude)
    const targetLat = Cesium.Math.toDegrees(cartographic.latitude)

    return calculateVerticalSector(centerLon, centerLat, targetLon, targetLat, radius)
}
//计算墙从原点到外围插入的点
const calculateVerticalSector = (
    centerLon: number,
    centerLat: number,
    targetLon: number,
    targetLat: number,
    radius: number,
) => {
    const positions: number[] = [
        centerLon,
        centerLat,
        0,
    ]

    for (let i = 0; i <= 90; i += 2) {
        const angle = Cesium.Math.toRadians(i)
        const horizontalScale = Math.cos(angle)
        positions.push(
            centerLon + (targetLon - centerLon) * horizontalScale,
            centerLat + (targetLat - centerLat) * horizontalScale,
            radius * Math.sin(angle),
        )
    }

    return positions
}

onBeforeUnmount(() => {
    removeRadarTick?.()
    removeRadarTick = undefined
    radarEntities.forEach((entity) => viewer?.entities.remove(entity))
    radarEntities.length = 0
})
</script>
<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>
