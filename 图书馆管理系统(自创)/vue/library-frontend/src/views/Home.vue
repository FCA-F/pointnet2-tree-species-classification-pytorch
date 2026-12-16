<template>
    <div class="home">
        <h2>图书馆管理系统</h2>

        <div class="cards">
            <el-card>
                <h3>图书管理</h3>
                <p>查询、筛选、借阅图书，管理员可以新增、修改和删除。</p>
                <el-button type="primary" @click="router.push('/books')">进入</el-button>
            </el-card>

            <el-card>
                <h3>我的借阅</h3>
                <p>查看自己的借阅记录，归还已借图书。</p>
                <el-button type="primary" @click="router.push('/my-borrows')">进入</el-button>
            </el-card>

            <el-card v-if="isAdmin">
                <h3>全部借阅</h3>
                <p>管理员查看所有用户的借阅记录。</p>
                <el-button type="primary" @click="router.push('/borrow-records')">进入</el-button>
            </el-card>
        </div>
    </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()
const loginUser = JSON.parse(localStorage.getItem('loginUser') || '{}')
const isAdmin = computed(() => loginUser.role === 'admin')
</script>

<style scoped>
.home {
    padding: 20px;
}

.cards {
    display: flex;
    gap: 16px;
    margin-top: 20px;
}

.cards .el-card {
    width: 280px;
}

.cards p {
    color: #606266;
}
</style>