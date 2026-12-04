import { createApp } from 'vue'
import SettingsApp from './SettingsApp.vue'
import './settings.css'

const theme = new URLSearchParams(location.search).get('theme')
document.documentElement.dataset.theme = theme === 'light' ? 'light' : 'dark'
document.title = '设置'

createApp(SettingsApp).mount('#app')
