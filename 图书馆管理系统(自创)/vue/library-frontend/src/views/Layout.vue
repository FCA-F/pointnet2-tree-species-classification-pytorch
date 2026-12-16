<template>
    <el-container class="layout">
        <el-aside width="220px" class="aside">
            <div class="logo">Library</div>

            <el-menu router :default-active="route.path" class="menu">
                <el-menu-item index="/home">首页</el-menu-item>
                <el-menu-item index="/books">图书管理</el-menu-item>
                <el-menu-item index="/my-borrows">我的借阅</el-menu-item>
                <el-menu-item v-if="isAdmin" index="/borrow-records">全部借阅</el-menu-item>
                <el-menu-item v-if="isAdmin" index="/operation-logs">操作日志</el-menu-item>
            </el-menu>
        </el-aside>

        <el-container>
            <el-header class="header">
                <span>{{ loginUser.nickname || loginUser.username }}</span>
                <el-tag>{{ loginUser.role }}</el-tag>
                <el-button type="danger" @click="handleLogout">退出登录</el-button>
            </el-header>

            <el-main class="main">
                <router-view />
            </el-main>
        </el-container>
    </el-container>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

const loginUser = JSON.parse(localStorage.getItem('loginUser') || '{}')

const isAdmin = computed(() => loginUser.role === 'admin')

const handleLogout = () => {
    localStorage.removeItem('token')
    localStorage.removeItem('loginUser')
    router.push('/login')
}
</script>

<style scoped>
.layout {
    min-height: 100vh;
}

.aside {
    background: #202938;
    color: white;
}

.logo {
    height: 56px;
    line-height: 56px;
    padding-left: 20px;
    font-size: 20px;
    font-weight: 700;
}

.menu {
    border-right: none;
}

.header {
    display: flex;
    align-items: center;
    justify-content: flex-end;
    gap: 12px;
    border-bottom: 1px solid #e5e7eb;
    background: white;
}

.main {
    background: #f5f7fa;
}
</style>