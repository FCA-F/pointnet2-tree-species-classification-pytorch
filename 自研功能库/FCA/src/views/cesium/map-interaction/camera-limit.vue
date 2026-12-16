<template>
    <div class="page-container">
        <CesiumWMMap @ready="onMapReady" />
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import { union } from '@turf/turf'
import type { FeatureCollection, MultiPolygon, Polygon } from 'geojson'
import { onBeforeUnmount } from 'vue'
import CesiumWMMap from '@/components/CesiumMap/CesiumWMMap.vue'
import { initCesiumBase } from '@/utils/cesium'

let viewer: Cesium.Viewer
let removeCameraClamp: (() => void) | undefined
let boundLineEntity: Cesium.Entity | undefined
let clampingCamera = false

// 边界统一维护：西、南、东、北

const cameraBounds = [117.4, 34.4, 119.2, 36.2]
const cameraBoundsRectangle = Cesium.Rectangle.fromDegrees(...cameraBounds)

const onMapReady = async (cesiumViewer: Cesium.Viewer) => {
    viewer = cesiumViewer

    await initCesiumBase(viewer, { TwoDimensional: true, destination: { lng: 118.393545, lat: 35.224552, height: 500000 }, })
    if (viewer.isDestroyed()) return



    // 缩放距离限制
    viewer.scene.screenSpaceCameraController.maximumZoomDistance = 600000
    viewer.scene.screenSpaceCameraController.minimumZoomDistance = 10000

    // 绘制红色边界线
    loadBound()

    // 注册每帧相机钳制
    removeCameraClamp = viewer.scene.preRender.addEventListener(clampCamera)
    // 初始化执行一次
    clampCamera()

    await loadLinyiBoundary(cesiumViewer)
}

//每帧钳制相机中心点不超出边界矩形
const clampCamera = () => {
    if (!viewer || viewer.isDestroyed() || clampingCamera) return

    const cartographic = viewer.camera.positionCartographic
    if (!cartographic) return

    // 经纬度钳制在边界内
    const longitude = Cesium.Math.clamp(
        cartographic.longitude,
        cameraBoundsRectangle.west,
        cameraBoundsRectangle.east,
    )
    const latitude = Cesium.Math.clamp(
        cartographic.latitude,
        cameraBoundsRectangle.south,
        cameraBoundsRectangle.north,
    )

    // 未越界直接返回，避免无意义的setView
    if (
        longitude === cartographic.longitude
        && latitude === cartographic.latitude
    ) {
        return
    }

    clampingCamera = true
    try {
        viewer.camera.setView({
            destination: Cesium.Cartesian3.fromRadians(
                longitude,
                latitude,
                cartographic.height,
            ),
        })
    } finally {
        clampingCamera = false
    }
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


//绘制矩形边界线
const loadBound = () => {
    if (!viewer) return
    const [west, south, east, north] = cameraBounds
    // 按顺时针拼接四个角点，闭合矩形
    const positions = Cesium.Cartesian3.fromDegreesArray([
        west, south,
        east, south,
        east, north,
        west, north,
        west, south // 闭合回到起点
    ])

    boundLineEntity = viewer.entities.add({
        polyline: {
            positions,
            material: Cesium.Color.RED,
            width: 4,
            depthFailMaterial: Cesium.Color.RED
        }
    })
}

// 组件卸载时完整清理
onBeforeUnmount(() => {
    // 移除相机监听
    removeCameraClamp?.()
    removeCameraClamp = undefined
})
</script>

<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>
