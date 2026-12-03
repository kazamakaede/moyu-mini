import { createApp } from 'vue'
import StartApp from './StartApp.vue'
import './start.css'

const theme = new URLSearchParams(location.search).get('theme')
document.documentElement.dataset.theme = theme === 'light' ? 'light' : 'dark'

createApp(StartApp).mount('#app')
