<template>
    <div class="page-container">
        <CesiumMap @ready="onMapReady" />
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import CesiumMap from '@/components/CesiumMap/CesiumMap.vue'
import { initCesiumBase } from '@/utils/cesium'

interface WindBarbSample {
    speed: number
    color: string
    feathers: number[]
    flag?: boolean
}

// Feather lengths are in pixels at the displayed icon size.
const samples: WindBarbSample[] = [
    { speed: 1.3, color: 'rgb(6, 245, 241)', feathers: [8] },
    { speed: 3.2, color: '#00d1ab', feathers: [14] },
    { speed: 4.2, color: '#00c659', feathers: [14, 7] },
    { speed: 5.5, color: '#4cdd44', feathers: [14, 14] },
    { speed: 7.5, color: '#87d948', feathers: [14, 14, 7] },
    { speed: 9.0, color: '#b4d764', feathers: [14, 14, 14] },
    { speed: 11.5, color: '#f0d342', feathers: [14, 14, 14, 7] },
    { speed: 14.0, color: '#ffc63b', feathers: [14, 14, 14, 14] },
    { speed: 15.5, color: '#ffac30', feathers: [14, 14, 14, 14, 7] },
    { speed: 20.3, color: '#ff8840', feathers: [], flag: true },
    { speed: 26.0, color: '#ff626b', feathers: [14, 7], flag: true },
]

const iconSize = 48
const shaftX = iconSize / 2
const shaftTop = 6

function drawWindBarb(sample: WindBarbSample) {
    const canvas = document.createElement('canvas')
    const resolution = 2
    canvas.width = canvas.height = iconSize * resolution
    const ctx = canvas.getContext('2d')!
    ctx.scale(resolution, resolution)
    ctx.lineCap = 'round'
    ctx.lineJoin = 'round'

    ctx.beginPath()
    ctx.moveTo(shaftX, shaftTop)
    ctx.lineTo(shaftX, iconSize - 4)

    if (sample.flag) {
        ctx.moveTo(shaftX, shaftTop)
        ctx.lineTo(shaftX + 14, shaftTop + 9)
        ctx.lineTo(shaftX, shaftTop + 9)
    }

    const featherTop = shaftTop + (sample.flag ? 15 : 0)
    for (const [index, length] of sample.feathers.entries()) {
        const y = featherTop + index * 6
        ctx.moveTo(shaftX, y)
        ctx.lineTo(shaftX + length, y + length / 5)
    }

    ctx.strokeStyle = sample.color
    ctx.lineWidth = 2.5
    ctx.stroke()
    return canvas
}

function fitWindBarbsView(viewer: Cesium.Viewer, longitude: number, latitude: number, spacing: number, halfRow: number) {
    const halfView = spacing * (halfRow + 1.2)
    viewer.camera.setView({
        destination: Cesium.Rectangle.fromDegrees(
            longitude - halfView,
            latitude - 0.008,
            longitude + halfView,
            latitude + 0.008,
        ),
    })
}

const onMapReady = async (viewer: Cesium.Viewer) => {
    await initCesiumBase(viewer, { TwoDimensional: true })
    if (viewer.isDestroyed()) return

    const longitude = 110.40740
    const latitude = 30.50721
    const spacing = 0.012
    const halfRow = (samples.length - 1) / 2
    fitWindBarbsView(viewer, longitude, latitude, spacing, halfRow)

    const billboards = viewer.scene.primitives.add(new Cesium.BillboardCollection())
    const labels = viewer.scene.primitives.add(new Cesium.LabelCollection())

    for (const [index, sample] of samples.entries()) {
        const position = Cesium.Cartesian3.fromDegrees(longitude + (index - halfRow) * spacing, latitude)
        billboards.add({
            position,
            image: drawWindBarb(sample),
            width: iconSize,
            height: iconSize,
            verticalOrigin: Cesium.VerticalOrigin.BOTTOM,
            disableDepthTestDistance: Number.POSITIVE_INFINITY,
        })
        labels.add({
            position,
            text: sample.speed.toFixed(1),
            font: '14px sans-serif',
            fillColor: Cesium.Color.WHITE,
            outlineColor: Cesium.Color.fromCssColorString('#202631'),
            outlineWidth: 3,
            style: Cesium.LabelStyle.FILL_AND_OUTLINE,
            horizontalOrigin: Cesium.HorizontalOrigin.CENTER,
            verticalOrigin: Cesium.VerticalOrigin.TOP,
            pixelOffset: new Cesium.Cartesian2(0, 4),
            disableDepthTestDistance: Number.POSITIVE_INFINITY,
        })
    }
    viewer.scene.requestRender()
}
</script>

<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>
