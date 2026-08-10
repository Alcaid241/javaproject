/** 文件职责：提供 router\index.ts 对应的前端基础能力。 */
import { createRouter, createWebHistory } from 'vue-router'
import AppShell from '../components/layout/AppShell.vue'
import { useAuthStore } from '../stores/auth'
import LoginView from '../views/LoginView.vue'
import RegisterView from '../views/RegisterView.vue'
import KnowledgeDocumentsView from '../views/KnowledgeDocumentsView.vue'
import KnowledgeGraphView from '../views/KnowledgeGraphView.vue'
import AgentOperationsView from '../views/AgentOperationsView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/chat' },
    { path: '/login', name: 'login', component: LoginView, meta: { guestOnly: true } },
    { path: '/register', name: 'register', component: RegisterView, meta: { guestOnly: true } },
    { path: '/chat', name: 'chat', component: AppShell, meta: { requiresAuth: true } },
    { path: '/knowledge/documents', name: 'knowledge-documents', component: KnowledgeDocumentsView, meta: { requiresAuth: true } },
    { path: '/knowledge/graph', name: 'knowledge-graph', component: KnowledgeGraphView, meta: { requiresAuth: true } },
    { path: '/agent/operations', name: 'agent-operations', component: AgentOperationsView, meta: { requiresAuth: true } },
  ],
})

router.beforeEach(async to => {
  const authStore = useAuthStore()
  // Protected navigation must revalidate the JWT with the backend instead of
  // trusting only the in-memory Pinia user left by a long-running browser tab.
  await authStore.initialize(Boolean(to.meta.requiresAuth))

  if (to.meta.requiresAuth && !authStore.user) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }

  if (to.meta.guestOnly && authStore.user) {
    return { name: 'chat' }
  }
})

export default router
