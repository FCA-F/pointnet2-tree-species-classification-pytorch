<template>
    <div class="page">
        <div class="header">
            <h2>操作日志</h2>
            <el-button @click="loadLogs">刷新</el-button>
        </div>

        <div class="table-tools">
            <div class="toolbar">
                <el-input v-model="username" placeholder="搜索用户名" clearable style="width: 180px"
                    @keyup.enter="handleSearch" />

                <el-input v-model="operation" placeholder="搜索操作" clearable style="width: 180px"
                    @keyup.enter="handleSearch" />

                <el-select v-model="success" placeholder="全部结果" clearable style="width: 140px">
                    <el-option label="成功" :value="1" />
                    <el-option label="失败" :value="0" />
                </el-select>

                <el-button type="primary" @click="handleSearch">搜索</el-button>
                <el-button @click="handleReset">重置</el-button>
            </div>

            <el-pagination v-model:current-page="page" v-model:page-size="size" :page-sizes="[10, 20, 50]"
                layout="total, sizes, prev, pager, next, jumper" :total="total" @current-change="loadLogs"
                @size-change="handleSizeChange" />
        </div>

        <el-table :data="logs" border style="width: 100%; margin-top: 16px">
            <el-table-column prop="id" label="ID" width="80" />
            <el-table-column prop="username" label="用户" width="120" />
            <el-table-column prop="role" label="角色" width="100" />
            <el-table-column prop="operation" label="操作" width="140" />

            <el-table-column label="请求" min-width="220">
                <template #default="{ row }">
                    <el-tag size="small">{{ row.requestMethod }}</el-tag>
                    <span class="uri">{{ row.requestUri }}</span>
                </template>
            </el-table-column>

            <el-table-column label="结果" width="100">
                <template #default="{ row }">
                    <el-tag v-if="row.success === 1" type="success">成功</el-tag>
                    <el-tag v-else type="danger">失败</el-tag>
                </template>
            </el-table-column>

            <el-table-column prop="statusCode" label="状态码" width="100" />
            <el-table-column prop="costTime" label="耗时(ms)" width="100" />
            <el-table-column prop="ip" label="IP" width="140" />
            <el-table-column prop="createTime" label="操作时间" width="180" />
            <el-table-column prop="errorMessage" label="错误信息" min-width="180" show-overflow-tooltip />
        </el-table>
    </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../api/request'

interface OperationLog {
    id: number
    username: string | null
    role: string | null
    operation: string
    requestMethod: string
    requestUri: string
    statusCode: number | null
    success: number
    errorMessage: string | null
    costTime: number
    ip: string | null
    createTime: string
}

const logs = ref<OperationLog[]>([])

const page = ref(1)
const size = ref(10)
const total = ref(0)

const username = ref('')
const operation = ref('')
const success = ref<number | null>(null)

const loadLogs = async () => {
    try {
        const res = await request.get('/operation-logs/page', {
            params: {
                page: page.value,
                size: size.value,
                username: username.value || undefined,
                operation: operation.value || undefined,
                success: success.value ?? undefined
            }
        })

        if (res.data.code === 200) {
            logs.value = res.data.data.records || []
            total.value = res.data.data.total || 0
        } else {
            ElMessage.error(res.data.message || '加载失败')
        }
    } catch (error: any) {
        ElMessage.error(error.response?.data?.message || '加载失败')
    }
}

const handleSearch = async () => {
    page.value = 1
    await loadLogs()
}

const handleReset = async () => {
    username.value = ''
    operation.value = ''
    success.value = null
    page.value = 1
    await loadLogs()
}

const handleSizeChange = async () => {
    page.value = 1
    await loadLogs()
}

onMounted(() => {
    loadLogs()
})
</script>

<style scoped>
.page {
    padding: 20px;
    background: white;
    min-height: calc(100vh - 100px);
}

.header {
    display: flex;
    align-items: center;
    justify-content: space-between;
}

.header h2 {
    margin: 0;
}

.table-tools {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16px;
    margin-top: 24px;
}

.toolbar {
    display: flex;
    align-items: center;
    gap: 12px;
}

.table-tools :deep(.el-pagination) {
    flex-shrink: 0;
}

.uri {
    margin-left: 8px;
}
</style>