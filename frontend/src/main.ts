import { createApp } from 'vue'
import App from './app/App.vue'
import { router } from './app/router'
import { session } from './auth/session'
import { autoFlushComments } from './features/comments/commentOutbox'
import { setupErrorReporting } from './observability/errorReporting'
import './styles/index.css'

const app = createApp(App)
setupErrorReporting(app)
app.use(router).mount('#app')
autoFlushComments(() => session.user?.userId ?? null)
