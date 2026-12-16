<template>
    <div class="login-page">
        <el-card class="login-card">
            <template #header>
                <h2>图书管理系统</h2>
            </template>

            <el-form :model="form" @submit.prevent="handleLogin"><!--提交时阻止浏览器刷新-->
                <el-form-item>
                    <el-input v-model="form.username" placeholder="请输入用户名" clearable />
                </el-form-item>

                <el-form-item>
                    <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password
                        @keyup.enter="handleLogin" />
                </el-form-item>

                <el-button type="primary" :loading="loading" style="width: 100%" @click="handleLogin">
                    登录
                </el-button>
                <el-button link type="primary" style="width: 100%; margin-top: 12px" @click="router.push('/register')">
                    没有账号？去注册
                </el-button>
            </el-form>
        </el-card>
    </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../api/request'

const router = useRouter()
const loading = ref(false)

const form = reactive({
    username: '',
    password: ''
})

const handleLogin = async () => {
    if (!form.username.trim()) {
        ElMessage.warning('请输入用户名')
        return
    }

    if (!form.password) {
        ElMessage.warning('请输入密码')
        return
    }

    loading.value = true

    try {
        const res = await request.post('/login', {
            username: form.username.trim(),
            password: form.password
        })

        if (res.data.code !== 200) {
            ElMessage.error(res.data.message || '登录失败')
            return
        }

        const loginData = res.data.data

        localStorage.setItem('token', loginData.token)//存到浏览器
        localStorage.setItem('loginUser', JSON.stringify(loginData))

        ElMessage.success('登录成功')
        await router.push('/books')
    } catch (error: any) {
        const message = error.response?.data?.message || '登录失败'
        ElMessage.error(message)
    } finally {
        loading.value = false
    }
}
</script>

<style scoped>
.login-page {
    min-height: 100vh;
    display: flex;
    align-items: center;
    justify-content: center;
    background: #f5f7fa;
}

.login-card {
    width: 360px;
}

.login-card h2 {
    margin: 0;
    text-align: center;
}
</style>