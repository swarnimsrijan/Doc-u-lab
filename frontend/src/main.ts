import { createApp } from 'vue'
import App from './app/App.vue'
import { router } from './app/router'
import { setupErrorReporting } from './observability/errorReporting'
import './styles/index.css'

const app = createApp(App)
setupErrorReporting(app)
app.use(router).mount('#app')
