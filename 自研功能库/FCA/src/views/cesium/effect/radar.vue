<template>
    <div class="page-container">
        <CesiumMap @ready="onMapReady" />
    </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount } from 'vue'
import * as Cesium from 'cesium'
import CesiumMap from '@/components/CesiumMap/CesiumMap.vue'
import DraggableModal from '@/components/Common/draggable-modal.vue'
import { initCesiumBase } from '@/utils/cesium'
import '@/components/Common/draggable-modal.css'

const RADAR_MATERIAL_TYPE = 'RadarMaterial'
const RADAR_CENTER = { lng: 80, lat: 15 }
const RADAR_RANGE_DEGREES = 0.012
let radarEntity: Cesium.Entity | undefined
let viewer: Cesium.Viewer

class RadarMaterialProperty {
    readonly isConstant = false//实时变化
    readonly definitionChanged = new Cesium.Event()//当属性定义发生变化时通知系统
    private readonly startTime = Date.now()//记录类实例化时的毫秒时间戳

    constructor(
        private readonly color = new Cesium.Color(0.28, 1.0, 0.38, 1.0),
        private readonly speed = 1.8,
        private readonly alpha = 0.9,
    ) {
        registerRadarMaterial()
    }

    getType(_time: Cesium.JulianDate) {//​ Cesium 内部用这个返回值判断该用哪个 fabric 定义来创建材质，通过这个关联着色
        return RADAR_MATERIAL_TYPE
    }

    getValue(//每帧被 Cesium 调用的方法。Cesium 的渲染循环每帧都会遍历所有 Entity，对每个 Property 调 getValue 拿最新值。
        _time?: Cesium.JulianDate,//Cesium 当前时间
        result?: {//Cesium 传入的复用对象，避免每帧 new 新对象产生 GC 压力
            uTime?: number
            uColor?: Cesium.Color
            uAlpha?: number
        },
    ) {
        const uniforms = result ?? {}
        uniforms.uTime = ((Date.now() - this.startTime) / 1000) * this.speed//转秒*速度
        uniforms.uColor = this.color
        uniforms.uAlpha = this.alpha
        return uniforms
    }

    equals(other?: Cesium.Property): boolean {//如果 Cesium 内部需要对比新旧 Property（比如你替换了材质），这个方法告诉它"这两个是不是等价的"。
        return this === other
            || (other instanceof RadarMaterialProperty
                && Cesium.Color.equals(this.color, other.color)
                && this.speed === other.speed
                && this.alpha === other.alpha)
    }
}

const registerRadarMaterial = () => {
    const materialCache = (Cesium.Material as any)._materialCache
    materialCache.addMaterial(RADAR_MATERIAL_TYPE, {
        fabric: {
            type: RADAR_MATERIAL_TYPE,
            uniforms: {
                uTime: 0,
                uColor: new Cesium.Color(0.28, 1.0, 0.38, 1.0),
                uAlpha: 0.9,
            },
            source: `
                czm_material czm_getMaterial(czm_materialInput materialInput)
                {
                    czm_material material = czm_getDefaultMaterial(materialInput);
                    vec2 st = materialInput.st;//uv
                    vec2 center = st - vec2(0.5);//把原点从左下角移动到正中心
                    float radius = length(center);//判断像素在圆内还是圆外
                    //circle = 1  →  像素在圆内，完全显示
                    //circle = 0  →  像素在圆外，完全不显示
                    //circle = 0~1  →  边缘柔和的过渡带
                    float circle = 1.0 - smoothstep(0.49, 0.5, radius);//裁剪程度

                    float angle = atan(center.y, center.x);
                    float sweepAngle = mod(uTime, 6.28318530718);//时间对2pai取模
                    /*
                    sectorAngle:  0 ─────────────── 1.08 ────── 1.18 ──→
                                    │   满亮度区域      │ 羽化边缘 │
                    sector:       1.0 ─────────────── 1.0 ──── 0.5 ── 0
                    */
                    float sectorWidth = 1.18;//高亮扇形总角度
                    float sectorAngle = mod(angle - sweepAngle + 6.28318530718, 6.28318530718);//当前像素的角度-扫描线的角度=相对角度差
                    float sector = 1.0 - smoothstep(sectorWidth - 0.10, sectorWidth, sectorAngle);//从扫描线前沿到扇形后缘，sector 从 1 平滑降到 0，形成一个扇形光束形状
                    sector *= smoothstep(0.0, 0.04, sectorAngle);//扫描线外前面加暗线

                    float centerGlow = 1.0 - smoothstep(0.0, 0.18, radius);//中心小范围高光（半径 0.18），额外加亮
                    float radialGlow = 1.0 - smoothstep(0.0, 0.5, radius);//让整个圆从内到外有颜色深浅变化
                    float sectorGradient = smoothstep(0.04, sectorWidth - 0.16, sectorAngle);//扇形内从暗到亮渐变

                    float alpha = circle * (0.50 + sector * sectorGradient * 0.34 + centerGlow * 0.10) * uAlpha;//0.4基础+扇形扫描叠加+中心高光叠加
                    vec3 deepGreen = vec3(0.02, 0.34, 0.10);
                    vec3 middleGreen = vec3(0.18, 0.74, 0.24);
                    vec3 lightGreen = vec3(0.70, 1.0, 0.62);
                    vec3 fillColor = mix(deepGreen, middleGreen, radialGlow * 0.65);//​从边缘到中心，颜色从深绿渐变到中绿
                    vec3 sectorColor = mix(fillColor, lightGreen, sectorGradient);//越靠近后缘颜色越偏荧光绿
                    vec3 radarColor = mix(fillColor, sectorColor, sector * 0.90);//即使扫描线完全扫过，sectorColor 最多只覆盖 90%，留 10% 底色。这样扫描线不会完全"覆盖"底色

                    material.diffuse = radarColor;
                    material.alpha = clamp(alpha, 0.0, 1.0);//[0,1]范围内
                    return material;
                }
            `,
        },
        translucent: () => true,
    })
}

const onMapReady = (cesiumViewer: Cesium.Viewer) => {
    viewer = cesiumViewer

    initCesiumBase(viewer, {
        destination: { lng: RADAR_CENTER.lng, lat: RADAR_CENTER.lat, height: 6000 },
    })

    addRadarEffect()
}

const addRadarEffect = () => {
    viewer.clock.shouldAnimate = true
    //viewer.scene.requestRenderMode = false

    const west = RADAR_CENTER.lng - RADAR_RANGE_DEGREES
    const south = RADAR_CENTER.lat - RADAR_RANGE_DEGREES
    const east = RADAR_CENTER.lng + RADAR_RANGE_DEGREES
    const north = RADAR_CENTER.lat + RADAR_RANGE_DEGREES

    radarEntity = viewer.entities.add({
        rectangle: {
            coordinates: Cesium.Rectangle.fromDegrees(west, south, east, north),
            height: 2,
            material: new RadarMaterialProperty(),
        },
    })
}

onBeforeUnmount(() => {
    if (radarEntity) {
        viewer.entities.remove(radarEntity)
        radarEntity = undefined
    }
})
</script>
<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>