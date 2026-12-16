/// <reference lib='webworker' />

export type TileWorkerConfig = {
    values: Float32Array
    columns: number
    tileSize: number
    rgbColors: number[][]
}

export type TileWorkerJob = {
    key: string
    startX: number
    startY: number
    stepX: number
    stepY: number
}

export type TileWorkerResult = { key: string, pixels: ArrayBuffer }

const worker = self as unknown as DedicatedWorkerGlobalScope
let config: TileWorkerConfig

function lerp(a: number, b: number, t: number) {
    return (1 - t) * a + t * b
}

function drawTile({ startX, startY, stepX, stepY }: TileWorkerJob) {
    const { values, columns, tileSize, rgbColors } = config
    const pixels = new Uint8ClampedArray(tileSize * tileSize * 4)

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
            const top = lerp(topLeft, topRight, tx)
            const bottom = lerp(bottomLeft, bottomRight, tx)
            const value = lerp(top, bottom, ty)
            const band = Math.min(Math.floor(value / 20), rgbColors.length - 1)
            const offset = (y * tileSize + x) * 4

            // Blend only the pixels that cross a color threshold at this level.
            const edge = Math.round(value / 20)
            const edgeOffset = value - edge * 20
            const dx = lerp(topRight - topLeft, bottomRight - bottomLeft, ty) * stepX
            const dy = (bottom - top) * stepY
            const halfWidth = 0.5 * (Math.abs(dx) + Math.abs(dy))
            if (edge > 0 && edge < rgbColors.length && Math.abs(edgeOffset) < halfWidth) {
                const t = 0.5 + edgeOffset / (2 * halfWidth)
                const lower = rgbColors[edge - 1]!
                const upper = rgbColors[edge]!
                for (let channel = 0; channel < 3; channel++) {
                    pixels[offset + channel] = lerp(lower[channel]!, upper[channel]!, t)
                }
            } else {
                const [red, green, blue] = rgbColors[band]!
                pixels[offset] = red!
                pixels[offset + 1] = green!
                pixels[offset + 2] = blue!
            }
            pixels[offset + 3] = 220
        }
    }
    return pixels.buffer
}

worker.onmessage = ({ data }: MessageEvent<TileWorkerConfig | TileWorkerJob>) => {
    if ('values' in data) {
        config = data
        return
    }
    const pixels = drawTile(data)
    const result: TileWorkerResult = { key: data.key, pixels }
    worker.postMessage(result, [pixels])
}
