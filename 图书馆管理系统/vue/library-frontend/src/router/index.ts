import { createRouter, createWebHistory } from 'vue-router'
import Layout from '../views/Layout.vue'
import Home from '../views/Home.vue'
import BookList from '../views/BookList.vue'
import Login from '../views/Login.vue'
import Register from '../views/Register.vue'
import MyBorrowRecords from '../views/MyBorrowRecords.vue'
import BorrowRecords from '../views/BorrowRecords.vue'
import OperationLogs from '../views/OperationLogs.vue'

const router = createRouter({
    history: createWebHistory(),
    routes: [
        { path: '/login', component: Login },
        { path: '/register', component: Register },
        {
            path: '/',
            component: Layout,
            redirect: '/home',//用户直接访问/时,自动跳到/home
            meta: { requiredAuth: true },//需要登录
            children: [
                { path: 'home', component: Home },
                { path: 'books', component: BookList },
                { path: 'my-borrows', component: MyBorrowRecords },
                {
                    path: 'borrow-records',
                    component: BorrowRecords,
                    meta: { adminOnly: true }
                },
                {
                    path: 'operation-logs',
                    component: OperationLogs,
                    meta: { adminOnly: true }
                }
            ]
        }
    ]
})

router.beforeEach((to) => {
    const token = localStorage.getItem('token')
    const loginUser = JSON.parse(localStorage.getItem('loginUser') || '{}')

    if (to.matched.some(item => item.meta.requiredAuth) && !token) {
        return '/login'
    }

    if (to.matched.some(item => item.meta.adminOnly) && loginUser.role !== 'admin') {
        return '/home'
    }
})

export default router