import { createApp } from 'vue'
import ReaderApp from './ReaderApp.vue'
import './reader.css'

const theme = new URLSearchParams(location.search).get('theme')
document.documentElement.dataset.theme = theme === 'light' ? 'light' : 'dark'

createApp(ReaderApp).mount('#app')
