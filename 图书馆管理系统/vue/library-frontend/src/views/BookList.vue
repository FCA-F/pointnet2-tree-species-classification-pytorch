<template>
    <div class="page">
        <!--新增图书按钮-->
        <div class="header">
            <h2>图书管理</h2>
            <el-button v-if="isAdmin" type="primary" @click="openDialog">新增图书</el-button>
        </div>
        <!--搜索/分页-->
        <div class="table-tools">
            <div class="toolbar">
                <el-input v-model="keyword" placeholder="搜索书名、作者、出版社、ISBN" clearable style="width: 280px" maxlength="50"
                    @keyup.enter="handleSearch" />

                <el-select v-model="categoryId" placeholder="全部分类" clearable style="width: 160px">
                    <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
                </el-select>

                <el-button type="primary" @click="handleSearch">搜索</el-button>
                <el-button @click="handleReset">重置</el-button>
            </div>

            <el-pagination v-model:current-page="page" v-model:page-size="size" :page-sizes="[5, 10, 20]"
                layout="total, sizes, prev, pager, next, jumper" :total="total" @current-change="loadBooks"
                @size-change="loadBooks" />
        </div>
        <!--显示表格-->
        <el-table :data="books" border style="width: 100%; margin-top: 16px">
            <el-table-column prop="id" label="ID" width="80" />
            <el-table-column label="分类" width="120">
                <template #default="{ row }">
                    {{ getCategoryName(row.categoryId) }}
                </template>
            </el-table-column>
            <el-table-column prop="title" label="书名" />
            <el-table-column prop="author" label="作者" />
            <el-table-column prop="publisher" label="出版社" />
            <el-table-column prop="isbn" label="ISBN" />
            <el-table-column prop="price" label="价格" width="100" />
            <el-table-column prop="stock" label="库存" width="100" />
            <el-table-column prop="description" label="描述" width="250" />
            <el-table-column label="操作" width="160">
                <template #default="{ row }">
                    <el-button type="success" link :disabled="row.stock <= 0" @click="handleBorrow(row)">
                        借阅
                    </el-button>

                    <el-button v-if="isAdmin" type="primary" link @click="openEdit(row)">
                        编辑
                    </el-button>

                    <el-button v-if="isAdmin" type="danger" link @click="handleDelete(row)">
                        删除
                    </el-button>
                </template>
            </el-table-column>
        </el-table>
        <!--增加/修改弹窗-->
        <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑图书' : '新增图书'" width="520px" destroy-on-close>
            <el-form ref="bookFormRef" :rules="rules" :model="form" label-width="80px">

                <el-form-item label="分类" prop="categoryId">
                    <el-select v-model="form.categoryId" placeholder="请选择分类" style="width: 100%">
                        <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
                    </el-select>
                </el-form-item>

                <el-form-item label="书名" prop="title">
                    <el-input v-model="form.title" />
                </el-form-item>

                <el-form-item label="作者" prop="author">
                    <el-input v-model="form.author" />
                </el-form-item>

                <el-form-item label="出版社">
                    <el-input v-model="form.publisher" />
                </el-form-item>

                <el-form-item label="ISBN" prop="isbn">
                    <el-input v-model="form.isbn" />
                </el-form-item>

                <el-form-item label="价格" prop="price">
                    <el-input-number v-model="form.price" :min="0" :precision="2" style="width: 100%" />
                </el-form-item>

                <el-form-item label="库存" prop="stock">
                    <el-input-number v-model="form.stock" :min="0" :step="1" style="width: 100%" />
                </el-form-item>

                <el-form-item label="简介">
                    <el-input v-model="form.description" type="textarea" :rows="4" />
                </el-form-item>
            </el-form>

            <template #footer>
                <el-button @click="dialogVisible = false">取消</el-button>
                <el-button type="primary" @click="submitAdd">保存</el-button>
            </template>
        </el-dialog>
    </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import request from '../api/request'

interface Book {
    id: number
    categoryId: number
    title: string
    author: string
    publisher: string
    isbn: string
    price: number
    stock: number
    description: string
}

interface Category {
    id: number
    name: string
    sort: number
}

interface AddBookForm {
    categoryId: number | null
    title: string
    author: string
    publisher: string
    isbn: string
    price: number | null
    stock: number
    description: string
}

const books = ref<Book[]>([])//书类集合
const categories = ref<Category[]>([])//分类类集合

const dialogVisible = ref(false)//弹窗是否可见
const isEdit = ref(false)//（修改与插入）是否是修改
const currentId = ref<number | null>(null)//当前选择的ID

const page = ref(1);//页码
const size = ref(10);//条数
const total = ref(0);//总条数

const keyword = ref('')//搜索关键字
const categoryId = ref<number | null>(null)//搜索分类

const bookFormRef = ref<FormInstance>();//绑定表格
const rules: FormRules<AddBookForm> = {//表格验证规则
    categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],//required: true这个字段是必填的;message校验不通过时弹的提示文字;trigger什么时候触发校验
    title: [{ required: true, message: '书名不能为空', trigger: 'blur' }],
    author: [{ required: true, message: '作者不能为空', trigger: 'blur' }],
    isbn: [{ required: true, message: 'ISBN不能为空', trigger: 'blur' }],
    price: [{ required: true, message: '价格不能为空', trigger: 'change' }],
    stock: [{ required: true, message: '库存不能为空', trigger: 'change' }]
}

const form = reactive<AddBookForm>({//插入/修改框架
    categoryId: null,
    title: '',
    author: '',
    publisher: '',
    isbn: '',
    price: null,
    stock: 0,
    description: ''
})

const loginUser = JSON.parse(localStorage.getItem('loginUser') || '{}')
const isAdmin = loginUser.role === 'admin'

onMounted(async () => {
    loadCategories()
    loadBooks()
})

//加载书
const loadBooks = async () => {
    const res = await request.get('/books/page', {
        params: {
            page: page.value,
            size: size.value,
            keyword: keyword.value || undefined,
            categoryId: categoryId.value || undefined
        }
    })
    books.value = res.data.data.records || []
    total.value = res.data.data.total || 0
}
//加载分类
const loadCategories = async () => {
    const res = await request.get('/categories')
    categories.value = res.data.data || []
}
//根据分类id获取分类name
const getCategoryName = (categoryId: number) => {
    return categories.value.find(item => item.id === categoryId)?.name || '-'
}
//打开弹窗
const openDialog = async () => {
    isEdit.value = false
    currentId.value = null
    resetForm()
    dialogVisible.value = true
    await nextTick()
    bookFormRef.value?.clearValidate()
}
//以修改方式打开弹窗
const openEdit = (row: Book) => {
    isEdit.value = true
    currentId.value = row.id
    form.categoryId = row.categoryId
    form.title = row.title
    form.author = row.author
    form.publisher = row.publisher
    form.isbn = row.isbn
    form.price = row.price
    form.stock = row.stock
    form.description = row.description
    dialogVisible.value = true
}
//清空弹窗
const resetForm = () => {
    form.categoryId = null
    form.title = ''
    form.author = ''
    form.publisher = ''
    form.isbn = ''
    form.price = null
    form.stock = 0
    form.description = ''
}
//提交
const submitAdd = async () => {
    if (!bookFormRef.value) return//提交弹窗没有信息
    //判断有无异常
    try {
        await bookFormRef.value.validate()
    }
    catch {
        return
    }
    //传入数据
    const payload = {
        categoryId: form.categoryId,
        title: form.title,
        author: form.author,
        publisher: form.publisher,
        isbn: form.isbn,
        price: form.price,
        stock: form.stock,
        description: form.description
    }

    const res = isEdit.value ?
        await request.put(`/books/${currentId.value}`, payload) ://更新
        await request.post(`/books`, payload)//插入


    if (res.data.code === 200) {
        ElMessage.success(isEdit.value ? '修改成功' : '新增成功')
        dialogVisible.value = false
        resetForm()
        await loadBooks()
    } else {
        ElMessage.error(res.data.message || '保存失败')
    }
}
//删除
const handleDelete = async (row: Book) => {
    try {
        await ElMessageBox.confirm(`确定删除《${row.title}》吗？`, '提示', {
            confirmButtonText: '确定',
            cancelButtonText: '取消',
            type: 'warning'
        })

        const res = await request.delete(`/books/${row.id}`)

        if (res.data.code === 200) {
            ElMessage.success('删除成功')
            await loadBooks()
        } else {
            ElMessage.error(res.data.message || '删除失败')
        }
    } catch {
        // 用户点取消，不处理
    }
}
//处理查询
const handleSearch = async () => {
    page.value = 1
    await loadBooks()
}
//清空查询
const handleReset = async () => {
    keyword.value = ''
    categoryId.value = null
    page.value = 1
    await loadBooks()
}

const handleBorrow = async (row: Book) => {
    try {
        const res = await request.post(`/books/${row.id}/borrow`)

        if (res.data.code === 200) {
            ElMessage.success('借阅成功')
            await loadBooks()
        } else {
            ElMessage.error(res.data.message || '借阅失败')
        }
    } catch (error: any) {
        ElMessage.error(error.response?.data?.message || '借阅失败')
    }
}


</script>

<style scoped>
.page {
    padding: 20px;
    background: #fff;
    min-height: 100vh;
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
</style>