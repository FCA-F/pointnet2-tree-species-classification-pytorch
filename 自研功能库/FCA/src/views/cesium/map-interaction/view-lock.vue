<template>
    <div class="page-container">
        <CesiumWMMap @ready="onMapReady" />
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import { onBeforeUnmount } from 'vue'
import { union } from '@turf/turf'
import CesiumWMMap from '@/components/CesiumMap/CesiumWMMap.vue'
import type { FeatureCollection, MultiPolygon, Polygon } from 'geojson'
import { initCesiumBase } from '@/utils/cesium'

let viewer: Cesium.Viewer
let removeCameraClamp: (() => void) | undefined
let removeCameraChanged: (() => void) | undefined
let boundLineEntity: Cesium.Entity | undefined
let clampingCamera = false

const cameraBounds = [116, 33, 121, 38]
const boundsEpsilon = 1

const onMapReady = async (cesiumViewer: Cesium.Viewer) => {
    viewer = cesiumViewer

    await initCesiumBase(viewer, {
        TwoDimensional: true,
        destination: { lng: 118.393545, lat: 35.224552, height: 300000 }
    })

    viewer.scene.screenSpaceCameraController.maximumZoomDistance = 500000
    viewer.scene.screenSpaceCameraController.minimumZoomDistance = 10000

    loadBound()
    await loadLinyiBoundary(cesiumViewer)

    removeCameraClamp = viewer.scene.preRender.addEventListener(
        constrainVisibleBounds,
    )
    removeCameraChanged = viewer.camera.changed.addEventListener(
        constrainVisibleBounds,
    )
    constrainVisibleBounds()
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
            arcType: Cesium.ArcType.NONE,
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
                arcType: Cesium.ArcType.NONE,
                width: 4,
                material: stroke,
            },
        })
    }

    await mapViewer.dataSources.add(source)
}

const getProjectedBounds = (cartographics: Cesium.Cartographic[]) => {
    const points = cartographics.map((point) => viewer.scene.mapProjection.project(point))
    return {
        west: Math.min(...points.map((point) => point.x)),
        south: Math.min(...points.map((point) => point.y)),
        east: Math.max(...points.map((point) => point.x)),
        north: Math.max(...points.map((point) => point.y)),
    }
}

// 获取当前屏幕四角在地图投影平面上的范围
const getVisibleProjectedBounds = () => {
    if (!viewer) return undefined

    const { clientWidth, clientHeight } = viewer.scene.canvas
    if (clientWidth <= 0 || clientHeight <= 0) return undefined

    const screenCorners = [
        new Cesium.Cartesian2(0, 0),
        new Cesium.Cartesian2(clientWidth, 0),
        new Cesium.Cartesian2(clientWidth, clientHeight),
        new Cesium.Cartesian2(0, clientHeight),
    ]
    const cartographics: Cesium.Cartographic[] = []

    for (const screenCorner of screenCorners) {
        const cartesian = viewer.camera.pickEllipsoid(
            screenCorner,
            viewer.scene.globe.ellipsoid,
        )
        if (!cartesian) return undefined

        const cartographic =
            viewer.scene.globe.ellipsoid.cartesianToCartographic(cartesian)
        if (!cartographic) return undefined

        cartographics.push(cartographic)
    }

    return getProjectedBounds(cartographics)
}

// 限制视野核心函数
const constrainVisibleBounds = () => {

    if (!viewer || viewer.isDestroyed() || clampingCamera) return

    const visibleBounds = getVisibleProjectedBounds()
    const cameraPosition = viewer.camera.positionCartographic

    if (!visibleBounds || !cameraPosition) return

    const visibleWidth = visibleBounds.east - visibleBounds.west
    const visibleHeight = visibleBounds.north - visibleBounds.south
    const bounds = getProjectedBounds([
        Cesium.Cartographic.fromDegrees(cameraBounds[0], cameraBounds[1]),
        Cesium.Cartographic.fromDegrees(cameraBounds[2], cameraBounds[3]),
    ])
    const boundsWidth = bounds.east - bounds.west
    const boundsHeight = bounds.north - bounds.south


    if (
        visibleWidth > boundsWidth + boundsEpsilon
        || visibleHeight > boundsHeight + boundsEpsilon
    ) {
        const zoomRatio = Math.max(
            visibleWidth / boundsWidth,
            visibleHeight / boundsHeight,
        )
        const zoomHeight = cameraPosition.height / zoomRatio

        clampingCamera = true
        try {
            const center = viewer.scene.mapProjection.unproject(new Cesium.Cartesian3(
                (visibleBounds.west + visibleBounds.east) / 2,
                (visibleBounds.south + visibleBounds.north) / 2,
                0,
            ))
            viewer.camera.setView({
                destination: Cesium.Cartesian3.fromRadians(center.longitude, center.latitude, zoomHeight),
            })
        } finally {
            clampingCamera = false
        }
        return
    }


    const visibleCenterX = (visibleBounds.west + visibleBounds.east) / 2
    const visibleCenterY = (visibleBounds.south + visibleBounds.north) / 2
    const centerX = Cesium.Math.clamp(
        visibleCenterX,
        bounds.west + visibleWidth / 2,
        bounds.east - visibleWidth / 2,
    )
    const centerY = Cesium.Math.clamp(
        visibleCenterY,
        bounds.south + visibleHeight / 2,
        bounds.north - visibleHeight / 2,
    )

    //如果修正量非常微小（在精度阈值内），说明已经在合法位置，不调用 setView，防止死循环。
    if (
        Math.abs(centerX - visibleCenterX) <= boundsEpsilon
        && Math.abs(centerY - visibleCenterY) <= boundsEpsilon
    ) {
        return
    }

    clampingCamera = true
    try {
        const center = viewer.scene.mapProjection.unproject(new Cesium.Cartesian3(centerX, centerY, 0))
        viewer.camera.setView({
            destination: Cesium.Cartesian3.fromRadians(
                center.longitude,
                center.latitude,
                cameraPosition.height,
            ),
        })
    } finally {
        clampingCamera = false
    }
}

//绘制边界
const loadBound = () => {
    if (!viewer) return

    const [west, south, east, north] = cameraBounds
    const positions = Cesium.Cartesian3.fromDegreesArray([
        west, south,
        east, south,
        east, north,
        west, north,
        west, south,
    ])

    boundLineEntity = viewer.entities.add({
        polyline: {
            positions,
            arcType: Cesium.ArcType.NONE,
            material: Cesium.Color.RED,
            width: 4,
            depthFailMaterial: Cesium.Color.RED,
        },
    })
}

onBeforeUnmount(() => {
    removeCameraClamp?.()
    removeCameraClamp = undefined
    removeCameraChanged?.()
    removeCameraChanged = undefined

    if (viewer && !viewer.isDestroyed() && boundLineEntity) {
        viewer.entities.remove(boundLineEntity)
        boundLineEntity = undefined
    }
})
</script>

<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>
