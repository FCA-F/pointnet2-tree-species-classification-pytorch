import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import App from './App.vue'
import router from './router'
import './assets/styles/app.css'
import './assets/styles/sidebar.css'

createApp(App).use(router).use(ElementPlus).mount('#app')
