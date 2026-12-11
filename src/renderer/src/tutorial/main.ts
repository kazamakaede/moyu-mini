import { createApp } from 'vue'
import TutorialApp from './TutorialApp.vue'
import './tutorial.css'

const theme = new URLSearchParams(location.search).get('theme')
document.documentElement.dataset.theme = theme === 'light' ? 'light' : 'dark'
document.title = '使用说明'

createApp(TutorialApp).mount('#app')
