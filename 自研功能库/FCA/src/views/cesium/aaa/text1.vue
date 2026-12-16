<template>
    <div class="page-container">
        <CesiumMap @ready="onMapReady" />
        <DraggableModal title="色斑图" :is-move="true" :is-initial-panel-switch="false">
            <div class="legend">
                <div class="legend-title">克里金插值</div>
                <div class="color-scale"></div>
                <div class="scale-labels">
                    <span>0-20</span><span>20-40</span><span>40-60</span><span>60-80</span><span>80-100</span>
                </div>
                <div class="sample-key"><span></span>样本点：{{ sampleCount }} 个</div>
            </div>
        </DraggableModal>
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import { onBeforeUnmount } from 'vue'
import CesiumMap from '@/components/CesiumMap/CesiumMap.vue'
import DraggableModal from '@/components/Common/draggable-modal.vue'
import '@/components/Common/draggable-modal.css'

const bounds = { west: 113.5, south: 30, east: 115.3, north: 31.1 }
const sampleCount = 100
const sampleColor = '#ffc857'
const neighborCount = 6
const bandColors = ['#313695', '#4575b4', '#ffffbf', '#f46d43', '#a50026']
const columns = 360
const rows = 220
const tileSize = 512
const maximumTileLevel = 10

type Location = { lng: number, lat: number }
type Sample = Location & { value: number }

let viewerRef: Cesium.Viewer | undefined
let colorLayer: Cesium.ImageryLayer | undefined
const sampleEntities: Cesium.Entity[] = []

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
            name: '样本点 ' + (index + 1),
            description: '经度：' + lng.toFixed(4) + '°<br>纬度：' + lat.toFixed(4) + '°<br>值：' + value,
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

        // The seventh point only sets the window radius. A neighbor fades to zero before it is replaced.
        const windowSquared = distances[neighborCount] ?? distances[distances.length - 1]! * 1.25
        if (windowSquared === 0) return points[indices[0]!]!.value
        const active = indices.slice(0, neighborCount).map((index, i) => ({
            index,
            taper: Math.max(0, 1 - distances[i]! / windowSquared) ** 2,
            target: covariance(Math.sqrt(distances[i]!)),
        })).filter(point => point.taper > 0)
        if (!active.length) return points[indices[0]!]!.value
        if (active.length === 1) return points[active[0]!.index]!.value

        // Scale the covariances and the ordinary-kriging weight constraint by the taper.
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

function createValueGrid(samples: Sample[]) {
    const values = new Float32Array(columns * rows)
    const predict = createKrigingPredictor(samples)
    const { west, south, east, north } = bounds
    for (let y = 0; y < rows; y++) {
        const lat = Cesium.Math.lerp(north, south, y / (rows - 1))
        for (let x = 0; x < columns; x++) {
            const lng = Cesium.Math.lerp(west, east, x / (columns - 1))
            values[y * columns + x] = predict(lng, lat)
        }
    }
    return values
}

function createColorSpotProvider(samples: Sample[]) {
    const values = createValueGrid(samples)
    const { west, south, east, north } = bounds
    const rectangle = Cesium.Rectangle.fromDegrees(west, south, east, north)
    const tilingScheme = new Cesium.GeographicTilingScheme({
        rectangle,
        numberOfLevelZeroTilesX: 2,
        numberOfLevelZeroTilesY: 2,
    })
    const rgbColors = bandColors.map(color => {
        const parsed = Cesium.Color.fromCssColorString(color)!
        return [parsed.red, parsed.green, parsed.blue].map(channel => Math.round(channel * 255))
    })

    async function requestImage(tileX: number, tileY: number, level: number) {
        const canvas = document.createElement('canvas')
        canvas.width = canvas.height = tileSize
        const context = canvas.getContext('2d')!
        const image = context.createImageData(tileSize, tileSize)
        const stepX = (columns - 1) / (tileSize * tilingScheme.getNumberOfXTilesAtLevel(level))
        const stepY = (rows - 1) / (tileSize * tilingScheme.getNumberOfYTilesAtLevel(level))
        const startX = tileX * tileSize
        const startY = tileY * tileSize

        // Sample the same value field in every tile before assigning colors.
        for (let y = 0; y < tileSize; y++) {
            const gridY = (startY + y + 0.5) * stepY
            const y0 = Math.floor(gridY)
            const ty = gridY - y0
            const rowTop = y0 * columns
            const rowBottom = rowTop + columns
            for (let x = 0; x < tileSize; x++) {
                const gridX = (startX + x + 0.5) * stepX
                const x0 = Math.floor(gridX)
                const tx = gridX - x0
                const topLeft = values[rowTop + x0]!
                const topRight = values[rowTop + x0 + 1]!
                const bottomLeft = values[rowBottom + x0]!
                const bottomRight = values[rowBottom + x0 + 1]!
                const top = Cesium.Math.lerp(topLeft, topRight, tx)
                const bottom = Cesium.Math.lerp(bottomLeft, bottomRight, tx)
                const value = Cesium.Math.lerp(top, bottom, ty)
                const band = Math.min(Math.floor(value / 20), rgbColors.length - 1)
                const offset = (y * tileSize + x) * 4

                // Blend only the pixels that cross a color threshold at this level.
                const edge = Math.round(value / 20)
                const edgeOffset = value - edge * 20
                const dx = Cesium.Math.lerp(topRight - topLeft, bottomRight - bottomLeft, ty) * stepX
                const dy = (bottom - top) * stepY
                const halfWidth = 0.5 * (Math.abs(dx) + Math.abs(dy))
                if (edge > 0 && edge < rgbColors.length && Math.abs(edgeOffset) < halfWidth) {
                    const t = 0.5 + edgeOffset / (2 * halfWidth)
                    const lower = rgbColors[edge - 1]!
                    const upper = rgbColors[edge]!
                    for (let channel = 0; channel < 3; channel++) {
                        image.data[offset + channel] = Cesium.Math.lerp(lower[channel]!, upper[channel]!, t)
                    }
                } else {
                    const [red, green, blue] = rgbColors[band]!
                    image.data[offset] = red!
                    image.data[offset + 1] = green!
                    image.data[offset + 2] = blue!
                }
                image.data[offset + 3] = 220
            }
        }
        context.putImageData(image, 0, 0)
        return canvas
    }

    const provider: Omit<Cesium.ImageryProvider, 'credit' | 'proxy' | 'tileDiscardPolicy'> = {
        rectangle,
        tilingScheme,
        tileWidth: tileSize,
        tileHeight: tileSize,
        minimumLevel: 0,
        maximumLevel: maximumTileLevel,
        hasAlphaChannel: true,
        errorEvent: new Cesium.Event(),
        getTileCredits: () => [],
        pickFeatures: () => undefined,
        requestImage,
    }
    return provider as Cesium.ImageryProvider
}

function onMapReady(viewer: Cesium.Viewer) {
    viewerRef = viewer
    const { west, south, east, north } = bounds
    viewer.camera.setView({
        destination: Cesium.Rectangle.fromDegrees(west - 0.12, south - 0.12, east + 0.12, north + 0.12),
    })
    const samples = generateSamples()
    drawSamples(viewer, samples)
    colorLayer = viewer.imageryLayers.addImageryProvider(createColorSpotProvider(samples))
    viewer.imageryLayers.raiseToTop(colorLayer)
}

onBeforeUnmount(() => {
    if (viewerRef && colorLayer) viewerRef.imageryLayers.remove(colorLayer, true)
    if (viewerRef) sampleEntities.forEach(entity => viewerRef!.entities.remove(entity))
})
</script>

<style scoped>
.page-container {
    position: relative;
    width: 100%;
    height: 100%;
}

.legend {
    width: 250px;
    font-size: 12px;
    line-height: 1.8;
}

.legend-title {
    font-weight: 600;
}

.color-scale {
    height: 14px;
    border: 1px solid #555;
    background: linear-gradient(90deg, #313695 0%, #4575b4 25%, #ffffbf 50%, #f46d43 75%, #a50026 100%);
}

.scale-labels {
    display: flex;
    justify-content: space-between;
    font-variant-numeric: tabular-nums;
    font-size: 10px;
}

.sample-key {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-top: 4px;
}

.sample-key span {
    width: 9px;
    height: 9px;
    border: 1px solid #252525;
    border-radius: 50%;
    background: #ffc857;
}
</style>
