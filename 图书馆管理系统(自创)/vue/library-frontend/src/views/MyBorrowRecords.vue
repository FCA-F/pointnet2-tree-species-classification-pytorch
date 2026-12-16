<template>
    <div class="page">
        <div class="header">
            <h2>我的借阅</h2>
            <el-button @click="loadRecords">刷新</el-button>
        </div>

        <el-table :data="records" border style="width: 100%; margin-top: 16px">
            <el-table-column prop="id" label="记录ID" width="100" />
            <el-table-column prop="bookId" label="图书ID" width="100" />
            <el-table-column prop="borrowTime" label="借阅时间" />
            <el-table-column prop="returnTime" label="归还时间" />
            <el-table-column label="状态" width="120">
                <template #default="{ row }">
                    <el-tag v-if="row.status === 1" type="warning">借阅中</el-tag>
                    <el-tag v-else type="success">已归还</el-tag>
                </template>
            </el-table-column>

            <el-table-column label="操作" width="120">
                <template #default="{ row }">
                    <el-button v-if="row.status === 1" type="primary" link @click="handleReturn(row)">
                        归还
                    </el-button>
                    <span v-else>-</span>
                </template>
            </el-table-column>
        </el-table>
    </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../api/request'

interface BorrowRecord {
    id: number
    userId: number
    bookId: number
    borrowTime: string
    returnTime: string | null
    status: number
}

const records = ref<BorrowRecord[]>([])

const loadRecords = async () => {
    const res = await request.get('/borrow-records/my')
    records.value = res.data.data || []
}

const handleReturn = async (row: BorrowRecord) => {
    try {
        await ElMessageBox.confirm('确定归还这本书吗？', '提示', {
            confirmButtonText: '确定',
            cancelButtonText: '取消',
            type: 'warning'
        })

        const res = await request.post(`/borrow-records/${row.id}/return`)

        if (res.data.code === 200) {
            ElMessage.success('归还成功')
            await loadRecords()
        } else {
            ElMessage.error(res.data.message || '归还失败')
        }
    } catch (error: any) {
        if (error === 'cancel') return
        ElMessage.error(error.response?.data?.message || '归还失败')
    }
}

onMounted(() => {
    loadRecords()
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
</style>