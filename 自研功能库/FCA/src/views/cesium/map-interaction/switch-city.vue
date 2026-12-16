<template>
    <div class="page-container">
        <Cesium2DMap @ready="onMapReady" />
        <DraggableModal title="市区切换">
            <el-select v-model="selectedRegion" @change="switchRegion" placeholder="选择区域" class="input">
                <el-option label="全市" value="371300" />
                <el-option v-for="district in districts" :key="district.code" :label="district.name"
                    :value="district.code" />
            </el-select>
        </DraggableModal>
    </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import * as Cesium from 'cesium'
import { pointOnFeature } from '@turf/turf'
import type { FeatureCollection, MultiPolygon, Polygon } from 'geojson'
import Cesium2DMap from '@/components/CesiumMap/CesiumWMMap.vue'
import DraggableModal from '@/components/Common/draggable-modal.vue'
import { initCesiumBase } from '@/utils/cesium'
import '@/components/Common/draggable-modal.css'

const districtCodes = [
    '371302', '371311', '371312', '371321', '371322', '371323',
    '371324', '371325', '371326', '371327', '371328', '371329',
]
const selectedRegion = ref('371300')
const districts = ref<{ code: string; name: string }[]>([])
let viewer: Cesium.Viewer
let citySource: Cesium.GeoJsonDataSource
const townshipSources = new Map<string, Cesium.GeoJsonDataSource>()

const onMapReady = async (cesiumViewer: Cesium.Viewer) => {
    viewer = cesiumViewer
    initCesiumBase(viewer, {
        destination: { lng: 118.4, lat: 35.29, height: 500000 },
        TwoDimensional: true
    })

    const cityData = await fetch('/cesium/LinYiGeojson/371300.geojson').then(response => response.json()) as FeatureCollection<Polygon | MultiPolygon>
    citySource = await loadRegion(cityData, 2)
    districts.value = cityData.features.map(feature => ({
        code: String(feature.properties?.id),
        name: String(feature.properties?.name),
    }))

    for (const code of districtCodes) {
        const data = await fetch(`/cesium/LinYiGeojson/${code}.geojson`).then(response => response.json()) as FeatureCollection<Polygon | MultiPolygon>
        const source = await loadRegion(data, 1.5)
        source.show = false
        townshipSources.set(code, source)
        await viewer.dataSources.add(source)
    }

    await viewer.dataSources.add(citySource)
}

const loadRegion = async (data: FeatureCollection<Polygon | MultiPolygon>, width: number) => {
    const stroke = Cesium.Color.fromCssColorString('#64e4ff').withAlpha(0.96)
    const source = await Cesium.GeoJsonDataSource.load(data, {
        fill: Cesium.Color.fromCssColorString('#1687d4').withAlpha(0.05),
    })

    for (const entity of source.entities.values) {
        const polygon = entity.polygon
        const positions = polygon?.hierarchy?.getValue(viewer.clock.currentTime)?.positions
        if (!polygon || !positions?.length) continue
        polygon.outline = new Cesium.ConstantProperty(false)
        entity.polyline = new Cesium.PolylineGraphics({
            positions: [...positions, positions[0]],
            width,
            material: stroke,
        })
    }

    for (const feature of data.features) {
        const name = feature.properties?.name
        if (!name) continue
        const [longitude, latitude] = pointOnFeature(feature).geometry.coordinates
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

    return source
}

const switchRegion = async (code: string) => {
    const isCity = code === '371300'
    citySource.show = isCity
    townshipSources.forEach((source, districtCode) => {
        source.show = !isCity && districtCode === code
    })

    if (isCity) {
        viewer.camera.flyTo({
            destination: Cesium.Cartesian3.fromDegrees(118.4, 35.29, 350000),
            duration: 0.6,
        })
    } else {
        const source = townshipSources.get(code)
        if (!source) return

        const positions = source.entities.values.flatMap(entity => {
            return entity.polygon?.hierarchy?.getValue(viewer.clock.currentTime)?.positions ?? []
        })
        if (!positions.length) return

        const bounds = Cesium.Rectangle.fromCartesianArray(positions)
        const longitudePadding = (bounds.east - bounds.west) * 0.16
        const latitudePadding = (bounds.north - bounds.south) * 0.16
        viewer.camera.flyTo({
            destination: Cesium.Rectangle.fromRadians(
                bounds.west - longitudePadding,
                bounds.south - latitudePadding,
                bounds.east + longitudePadding,
                bounds.north + latitudePadding,
            ),
            duration: 0.6,
        })
    }
}
</script>

<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>
