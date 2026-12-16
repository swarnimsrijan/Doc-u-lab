import { createApp } from 'vue'
import App from './App.vue'
import { router } from './router'
import { setupErrorReporting } from './observability/errorReporting'
import './style.css'

const app = createApp(App)
setupErrorReporting(app)
app.use(router).mount('#app')
