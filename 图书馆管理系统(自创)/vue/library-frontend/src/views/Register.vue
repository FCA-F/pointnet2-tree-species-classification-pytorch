<template>
    <div class="register-page">
        <el-card class="register-card">
            <template #header>
                <h2>注册账号</h2>
            </template>

            <el-form ref="registerFormRef" :model="form" :rules="rules" label-width="90px">
                <el-form-item label="用户名" prop="username">
                    <el-input v-model="form.username" placeholder="请输入用户名" clearable />
                </el-form-item>

                <el-form-item label="密码" prop="password">
                    <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password />
                </el-form-item>

                <el-form-item label="确认密码" prop="confirmPassword">
                    <el-input v-model="form.confirmPassword" type="password" placeholder="请再次输入密码" show-password />
                </el-form-item>

                <el-form-item label="昵称">
                    <el-input v-model="form.nickname" placeholder="请输入昵称，可不填" clearable />
                </el-form-item>

                <el-button type="primary" :loading="loading" style="width: 100%" @click="handleRegister">
                    注册
                </el-button>

                <el-button link type="primary" style="width: 100%; margin: 12px 0 0" @click="router.push('/login')">
                    已有账号？返回登录
                </el-button>
            </el-form>
        </el-card>
    </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import request from '../api/request'

const router = useRouter()
const loading = ref(false)
const registerFormRef = ref<FormInstance>()

interface RegisterForm {
    username: string
    password: string
    confirmPassword: string
    nickname: string
}

const form = reactive<RegisterForm>({
    username: '',
    password: '',
    confirmPassword: '',
    nickname: ''
})

const validateConfirmPassword = (
    _rule: unknown,
    value: string,
    callback: (error?: Error) => void
) => {
    if (!value) {
        callback(new Error('请再次输入密码'))
    } else if (value !== form.password) {
        callback(new Error('两次密码不一致'))
    } else {
        callback()
    }
}

const rules: FormRules<RegisterForm> = {
    username: [
        {
            required: true,
            message: '请输入用户名',
            trigger: 'blur'
        },
        {
            min: 3,
            max: 20,
            message: '用户名长度必须是3到20位',
            trigger: 'blur'
        }
    ],
    password: [
        {
            required: true,
            message: '请输入密码',
            trigger: 'blur'
        },
        {
            min: 6,
            max: 20,
            message: '密码长度必须是6到20位',
            trigger: 'blur'
        }
    ],
    confirmPassword: [
        {
            validator: validateConfirmPassword,
            trigger: 'blur'
        }
    ]
}

const handleRegister = async () => {
    if (!registerFormRef.value) {
        return
    }

    try {
        await registerFormRef.value.validate()

        loading.value = true

        const res = await request.post('/register', {
            username: form.username.trim(),
            password: form.password,
            confirmPassword: form.confirmPassword,
            nickname: form.nickname.trim()
        })

        if (res.data.code !== 200) {
            ElMessage.error(res.data.message || '注册失败')
            return
        }

        ElMessage.success('注册成功，请登录')
        await router.push('/login')
    } catch (error: any) {
        const message = error.response?.data?.message || '注册失败'
        ElMessage.error(message)
    } finally {
        loading.value = false
    }
}
</script>

<style scoped>
.register-page {
    min-height: 100vh;
    display: flex;
    align-items: center;
    justify-content: center;
    background: #f5f7fa;
}

.register-card {
    width: 420px;
}

.register-card h2 {
    margin: 0;
    text-align: center;
}
</style>