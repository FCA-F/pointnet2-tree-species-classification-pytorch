<template>
    <div class="page-container">
        <CesiumMap @ready="onMapReady" />
        <DraggableModal title="网格值">
            <div class="grid-status">
                <div>网格：{{ level?.name ?? '—' }} · {{ cellCount }} 格</div>
                <div class="sample-key"><span></span> 样本点：{{ sampleCount }} 个</div>
            </div>
        </DraggableModal>
    </div>
</template>

<script setup lang="ts">
import * as Cesium from 'cesium'
import { computed, onBeforeUnmount, shallowRef } from 'vue'
import CesiumMap from '@/components/CesiumMap/CesiumMap.vue'
import DraggableModal from '@/components/Common/draggable-modal.vue'
import '@/components/Common/draggable-modal.css'

const bounds = { west: 113.5, south: 30, east: 115.3, north: 31.1 }
const sampleCount = 30
const sampleColor = '#ffc857'
const neighborCount = 6
const levels = [
    { name: '细', columns: 40, rows: 24, maxZoomWidthRatio: 0.3 },
    { name: '中', columns: 20, rows: 12, maxZoomWidthRatio: 0.6 },
    { name: '粗', columns: 10, rows: 6, maxZoomWidthRatio: Infinity },
]
type GridLevel = (typeof levels)[number]
type Location = { lng: number, lat: number }
type Sample = Location & { value: number }

const level = shallowRef<GridLevel>()
const cellCount = computed(() => level.value ? level.value.columns * level.value.rows : 0)
let removeZoomListener: (() => void) | undefined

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
        viewer.entities.add({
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
        })
    })
}

const lngKm = 111.32 * Math.cos(Cesium.Math.toRadians((bounds.south + bounds.north) / 2))
const distance = (a: Location, b: Location) => Math.hypot((a.lng - b.lng) * lngKm, (a.lat - b.lat) * 111.32)

// 演示使用固定的球状半变异函数：变程 65 km，基台归一化为 1。
function semivariance(km: number) {
    if (km === 0) return 0
    const ratio = Math.min(km / 65, 1)
    return 0.08 + 0.92 * ratio * (1.5 - 0.5 * ratio * ratio)
}

function krigingValue(location: Location, samples: Sample[]) {
    const nearest = samples.map(sample => ({ sample, km: distance(location, sample) }))
        .sort((a, b) => a.km - b.km).slice(0, neighborCount)
    if (nearest[0]!.km === 0) return nearest[0]!.sample.value

    // 普通克里金增广方程，最后一行约束权重之和为 1。
    const matrix = nearest.map(({ sample, km }) => [
        ...nearest.map(other => semivariance(distance(sample, other.sample))), 1, semivariance(km),
    ])
    matrix.push([...nearest.map(() => 1), 0, 1])

    // 带部分选主元的消元，右端列最终为权重和拉格朗日乘子。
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

    const value = nearest.reduce((sum, { sample }, i) => sum + sample.value * matrix[i]![size]!, 0)
    return Cesium.Math.clamp(value, 0, 100)
}

function generateGridValues({ columns, rows }: GridLevel, samples: Sample[]) {
    const { west, south, east, north } = bounds
    const dx = (east - west) / columns, dy = (north - south) / rows
    const cells: Sample[] = []
    for (let row = 0; row < rows; row++) {
        for (let column = 0; column < columns; column++) {
            const lng = west + (column + 0.5) * dx, lat = south + (row + 0.5) * dy
            cells.push({ lng, lat, value: krigingValue({ lng, lat }, samples) })
        }
    }
    return { columns, rows, cells }
}

function createGridImageryProvider({ columns, rows, cells }: ReturnType<typeof generateGridValues>) {
    const { west, south, east, north } = bounds
    const tileSize = 512
    const maximumLevel = 12
    const padding = 64
    const width = 2048, height = 1440
    const cellWidth = width / columns, cellHeight = height / rows
    const fontSize = Math.round(0.22 * Math.min(cellWidth, cellHeight))
    const values = cells.map(({ value }) => value.toFixed(1))
    const longitudePadding = padding * (east - west) / width
    const latitudePadding = padding * (north - south) / height
    const rectangle = Cesium.Rectangle.fromDegrees(
        west - longitudePadding, south - latitudePadding, east + longitudePadding, north + latitudePadding,
    )
    const tilingScheme = new Cesium.GeographicTilingScheme({
        rectangle,
        numberOfLevelZeroTilesX: 1,
        numberOfLevelZeroTilesY: 1,
    })

    async function requestImage(x: number, y: number, tileLevel: number) {
        const canvas = document.createElement('canvas')
        canvas.width = canvas.height = tileSize
        const ctx = canvas.getContext('2d')!
        const spanX = (width + 2 * padding) / 2 ** tileLevel
        const spanY = (height + 2 * padding) / 2 ** tileLevel

        // 各瓦片共享同一套坐标。按需重绘文字和线条，跨瓦片内容交给画布裁切。
        ctx.setTransform(tileSize / spanX, 0, 0, tileSize / spanY, -x * tileSize, -y * tileSize)
        const firstColumn = Math.max(0, Math.floor((x * spanX - padding) / cellWidth) - 1)
        const lastColumn = Math.min(columns - 1, Math.ceil(((x + 1) * spanX - padding) / cellWidth))
        const firstRow = Math.max(0, Math.floor((y * spanY - padding) / cellHeight) - 1)
        const lastRow = Math.min(rows - 1, Math.ceil(((y + 1) * spanY - padding) / cellHeight))

        ctx.lineWidth = Math.max(1.5, fontSize / 10)
        ctx.strokeStyle = 'rgba(0, 255, 255, 0.4)'
        ctx.beginPath()
        for (let column = Math.max(1, firstColumn); column <= lastColumn; column++) {
            const px = padding + column * cellWidth
            ctx.moveTo(px, padding)
            ctx.lineTo(px, padding + height)
        }
        for (let row = Math.max(1, firstRow); row <= lastRow; row++) {
            const py = padding + row * cellHeight
            ctx.moveTo(padding, py)
            ctx.lineTo(padding + width, py)
        }
        ctx.stroke()
        ctx.lineWidth *= 2
        ctx.strokeStyle = '#00ffff'
        ctx.strokeRect(padding, padding, width, height)

        ctx.font = `bold ${fontSize}px sans-serif`
        ctx.textAlign = 'center'
        ctx.textBaseline = 'middle'
        ctx.lineJoin = 'round'
        ctx.lineWidth = Math.max(2, fontSize / 5)
        ctx.strokeStyle = '#161616'
        ctx.fillStyle = '#fff'
        for (let row = firstRow; row <= lastRow; row++) {
            const py = padding + (row + 0.5) * cellHeight
            for (let column = firstColumn; column <= lastColumn; column++) {
                const px = padding + (column + 0.5) * cellWidth
                // 瓦片从北往南编号，插值结果从南往北存储。
                const text = values[(rows - 1 - row) * columns + column]!
                ctx.strokeText(text, px, py)
                ctx.fillText(text, px, py)
            }
        }
        return canvas
    }

    // Cesium 运行时允许省略 credit、proxy 和 tileDiscardPolicy。
    const provider: Omit<Cesium.ImageryProvider, 'credit' | 'proxy' | 'tileDiscardPolicy'> = {
        rectangle,
        tilingScheme,
        tileWidth: tileSize,
        tileHeight: tileSize,
        minimumLevel: 0,
        maximumLevel,
        hasAlphaChannel: true,
        errorEvent: new Cesium.Event(),
        getTileCredits: () => [],
        pickFeatures: () => undefined,
        requestImage,
    }
    return provider as Cesium.ImageryProvider
}

function onMapReady(viewer: Cesium.Viewer) {
    const { west, south, east, north } = bounds
    viewer.camera.setView({
        destination: Cesium.Rectangle.fromDegrees(west - 0.12, south - 0.12, east + 0.12, north + 0.12),
    })
    const initialHeight = viewer.camera.positionCartographic.height

    const samples = generateSamples()
    drawSamples(viewer, samples)
    const providers = new Map<GridLevel, Cesium.ImageryProvider>()
    let activeLayer: Cesium.ImageryLayer | undefined

    function updateGrid() {
        const ratio = viewer.camera.positionCartographic.height / initialHeight
        const next = levels.find(item => ratio <= item.maxZoomWidthRatio)
        if (!next || next === level.value) return
        const provider = providers.get(next) ?? createGridImageryProvider(generateGridValues(next, samples))
        providers.set(next, provider)
        if (activeLayer) viewer.imageryLayers.remove(activeLayer)
        activeLayer = viewer.imageryLayers.addImageryProvider(provider)
        level.value = next
    }

    updateGrid()
    removeZoomListener = viewer.scene.preUpdate.addEventListener(updateGrid)
}

onBeforeUnmount(() => removeZoomListener?.())
</script>
<style scoped>
.page-container {
    position: relative;
    width: 100%;
    height: 100%;
}

.grid-status {
    width: 138px;
    font-size: 13px;
    line-height: 1.8;
    font-variant-numeric: tabular-nums;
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
