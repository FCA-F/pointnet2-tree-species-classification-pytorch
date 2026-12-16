<template>
    <div class="page-container">
        <CesiumMap @ready="onMapReady" />
        <DraggableModal title="像素网格值">
            <div class="grid-status">
                <div>克里金插值</div>
                <div>屏幕间距：{{ spacing }} px</div>
                <div>当前显示：{{ valueCount }} 个</div>
                <div class="sample-key"><span></span>样本点：{{ sampleCount }} 个</div>
            </div>
        </DraggableModal>
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import { onBeforeUnmount, ref } from 'vue'
import CesiumMap from '@/components/CesiumMap/CesiumMap.vue'
import DraggableModal from '@/components/Common/draggable-modal.vue'
import '@/components/Common/draggable-modal.css'

const bounds = { west: 113.5, south: 30, east: 115.3, north: 31.1 }
const sampleCount = 100
const sampleColor = '#ffc857'
const neighborCount = 6
const maximumPointCount = 1200
const spacingByZoom = [
    { minimumHeight: 300_000, spacing: 70 },
    { minimumHeight: 100_000, spacing: 60 },
    { minimumHeight: 40_000, spacing: 55 },
    { minimumHeight: 0, spacing: 55 },
]
type Location = { lng: number, lat: number }
type Sample = Location & { value: number }

const spacing = ref(55)
const valueCount = ref(0)
let viewerRef: Cesium.Viewer | undefined
let timer: number | undefined
let removeMoveStart: (() => void) | undefined
let removeMoveEnd: (() => void) | undefined
let removeResize: (() => void) | undefined
const sampleEntities: Cesium.Entity[] = []
const gridEntities: Cesium.Entity[] = []
let boundaryEntity: Cesium.Entity | undefined

function drawBoundary(viewer: Cesium.Viewer) {
    const { west, south, east, north } = bounds
    boundaryEntity = viewer.entities.add({
        name: '像素网格范围',
        polyline: {
            positions: Cesium.Cartesian3.fromDegreesArray([
                west, south,
                east, south,
                east, north,
                west, north,
                west, south,
            ]),
            width: 3,
            material: Cesium.Color.RED,
            clampToGround: true,
            arcType: Cesium.ArcType.RHUMB,
        },
    })
}

function generateSamples(): Sample[] {
    const { west, south, east, north } = bounds
    return Array.from({ length: sampleCount }, () => ({
        lng: west + Math.random() * (east - west),
        lat: south + Math.random() * (north - south),
        value: Math.floor(Math.random() * 101),
    }))
}

function drawSamples(viewer: Cesium.Viewer, samples: Sample[]) {
    const color = Cesium.Color.fromCssColorString(sampleColor)
    samples.forEach(({ lng, lat, value }, index) => {
        sampleEntities.push(viewer.entities.add({
            name: `样本点 ${index + 1}`,
            description: `经度：${lng.toFixed(4)}°<br>纬度：${lat.toFixed(4)}°<br>值：${value}`,
            position: Cesium.Cartesian3.fromDegrees(lng, lat),
            point: {
                pixelSize: 8,
                color,
                outlineColor: Cesium.Color.BLACK,
                outlineWidth: 1,
                heightReference: Cesium.HeightReference.CLAMP_TO_GROUND,
            },
            label: {
                text: String(value),
                font: 'bold 14px sans-serif',
                fillColor: color,
                outlineColor: Cesium.Color.BLACK,
                outlineWidth: 2,
                style: Cesium.LabelStyle.FILL_AND_OUTLINE,
                verticalOrigin: Cesium.VerticalOrigin.BOTTOM,
                pixelOffset: new Cesium.Cartesian2(0, -8),
                heightReference: Cesium.HeightReference.CLAMP_TO_GROUND,
            },
        }))
    })
}

const lngKm = 111.32 * Math.cos(Cesium.Math.toRadians((bounds.south + bounds.north) / 2))
const latKm = 111.32
const rangeKm = 65

function covariance(km: number) {
    const ratio = Math.min(km / rangeKm, 1)
    return 0.92 * (1 - ratio * (1.5 - 0.5 * ratio * ratio))
}

function solveKrigingSystem(matrix: number[][]) {
    const size = matrix.length
    for (let column = 0; column < size; column++) {
        let pivot = column
        for (let row = column + 1; row < size; row++) {
            if (Math.abs(matrix[row]![column]!) > Math.abs(matrix[pivot]![column]!)) pivot = row
        }
        const pivotRow = matrix[pivot]!
        matrix[pivot] = matrix[column]!
        matrix[column] = pivotRow
        const divisor = pivotRow[column]!
        for (let j = column; j <= size; j++) pivotRow[j] = pivotRow[j]! / divisor
        for (let row = 0; row < size; row++) {
            if (row === column) continue
            const current = matrix[row]!
            const factor = current[column]!
            for (let j = column; j <= size; j++) current[j] = current[j]! - factor * pivotRow[j]!
        }
    }
    return matrix.map(row => row[size]!)
}

function createKrigingPredictor(samples: Sample[]) {
    const points = samples.map(({ lng, lat, value }) => ({
        x: (lng - bounds.west) * lngKm,
        y: (lat - bounds.south) * latKm,
        value,
    }))
    const pairCovariance = points.map(a => points.map(b => covariance(Math.hypot(a.x - b.x, a.y - b.y))))
    const searchCount = Math.min(points.length, neighborCount + 1)

    return (lng: number, lat: number) => {
        const x = (lng - bounds.west) * lngKm
        const y = (lat - bounds.south) * latKm
        const indices: number[] = []
        const distances: number[] = []
        for (let i = 0; i < points.length; i++) {
            const point = points[i]!
            const squared = (point.x - x) ** 2 + (point.y - y) ** 2
            let at = distances.length
            while (at > 0 && squared < distances[at - 1]!) at--
            if (at >= searchCount) continue
            indices.splice(at, 0, i)
            distances.splice(at, 0, squared)
            if (indices.length > searchCount) {
                indices.pop()
                distances.pop()
            }
        }

        const windowSquared = distances[neighborCount] ?? distances[distances.length - 1]! * 1.25
        if (windowSquared === 0) return points[indices[0]!]!.value
        const active = indices.slice(0, neighborCount).map((index, i) => ({
            index,
            taper: Math.max(0, 1 - distances[i]! / windowSquared) ** 2,
            target: covariance(Math.sqrt(distances[i]!)),
        })).filter(point => point.taper > 0)
        if (!active.length) return points[indices[0]!]!.value
        if (active.length === 1) return points[active[0]!.index]!.value

        const matrix = active.map((a, i) => [
            ...active.map((b, j) => i === j ? 1 : a.taper * b.taper * pairCovariance[a.index]![b.index]!),
            a.taper,
            a.taper * a.target,
        ])
        matrix.push([...active.map(point => point.taper), 0, 1])
        const weights = solveKrigingSystem(matrix)
        const value = active.reduce((sum, { index, taper }, i) => sum + taper * weights[i]! * points[index]!.value, 0)
        return Cesium.Math.clamp(value, 0, 100)
    }
}

function clearGrid() {
    if (!viewerRef) return
    gridEntities.forEach(entity => viewerRef!.entities.remove(entity))
    gridEntities.length = 0
    valueCount.value = 0
}

function rebuildGrid() {
    if (!viewerRef || viewerRef.isDestroyed()) return
    const viewer = viewerRef
    const { canvas, globe } = viewer.scene
    const width = canvas.clientWidth
    const height = canvas.clientHeight
    const cameraHeight = viewer.camera.positionCartographic.height
    spacing.value = spacingByZoom.find(item => cameraHeight >= item.minimumHeight)?.spacing ?? 55
    let step = Math.max(spacing.value, Math.sqrt(width * height / maximumPointCount))
    while (Math.ceil(width / step) * Math.ceil(height / step) > maximumPointCount) step *= 1.05

    const predict = createKrigingPredictor(currentSamples)
    const screen = new Cesium.Cartesian2()
    const { west, south, east, north } = bounds
    for (let y = step / 2; y < height; y += step) {
        for (let x = step / 2; x < width; x += step) {
            screen.x = x
            screen.y = y
            const world = viewer.camera.pickEllipsoid(screen, globe.ellipsoid)
            if (!world) continue
            const position = Cesium.Cartographic.fromCartesian(world)
            const lng = Cesium.Math.toDegrees(position.longitude)
            const lat = Cesium.Math.toDegrees(position.latitude)
            if (lng < west || lng > east || lat < south || lat > north) continue
            const value = predict(lng, lat)
            gridEntities.push(viewer.entities.add({
                position: Cesium.Cartesian3.fromRadians(position.longitude, position.latitude),
                label: {
                    text: new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 1, useGrouping: false }).format(value),
                    font: 'bold 14px "Microsoft YaHei", sans-serif',
                    fillColor: Cesium.Color.WHITE,
                    showBackground: false,
                    pixelOffset: new Cesium.Cartesian2(0, -7),
                    horizontalOrigin: Cesium.HorizontalOrigin.CENTER,
                    verticalOrigin: Cesium.VerticalOrigin.BOTTOM,
                    disableDepthTestDistance: Number.POSITIVE_INFINITY,
                },
            }))
        }
    }
    valueCount.value = gridEntities.length
    viewer.scene.requestRender()
}

let currentSamples: Sample[] = []
function scheduleRebuild(delay = 180) {
    if (timer !== undefined) window.clearTimeout(timer)
    timer = window.setTimeout(() => {
        timer = undefined
        rebuildGrid()
    }, delay)
}

function onMapReady(viewer: Cesium.Viewer) {
    viewerRef = viewer
    const { west, south, east, north } = bounds
    viewer.camera.setView({
        destination: Cesium.Rectangle.fromDegrees(west - 0.12, south - 0.12, east + 0.12, north + 0.12),
    })
    drawBoundary(viewer)
    currentSamples = generateSamples()
    drawSamples(viewer, currentSamples)
    rebuildGrid()
    removeMoveStart = viewer.camera.moveStart.addEventListener(() => {
        if (timer !== undefined) window.clearTimeout(timer)
        timer = undefined
        clearGrid()
    })
    removeMoveEnd = viewer.camera.moveEnd.addEventListener(() => scheduleRebuild())
    const onResize = () => scheduleRebuild()
    window.addEventListener('resize', onResize)
    removeResize = () => window.removeEventListener('resize', onResize)
}

onBeforeUnmount(() => {
    if (timer !== undefined) window.clearTimeout(timer)
    removeMoveStart?.()
    removeMoveEnd?.()
    removeResize?.()
    clearGrid()
    if (viewerRef && boundaryEntity) viewerRef.entities.remove(boundaryEntity)
    if (viewerRef) sampleEntities.forEach(entity => viewerRef!.entities.remove(entity))
})
</script>

<style scoped>
.page-container {
    position: relative;
    width: 100%;
    height: 100%;
}

.grid-status {
    width: 160px;
    font-size: 13px;
    line-height: 1.8;
    font-variant-numeric: tabular-nums;
}

.sample-key {
    display: flex;
    align-items: center;
    gap: 6px;
}

.sample-key span {
    display: inline-block;
    width: 8px;
    height: 8px;
    border: 1px solid #252525;
    border-radius: 50%;
    background: #ffc857;
}
</style>
