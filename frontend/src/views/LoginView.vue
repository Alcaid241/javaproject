<!-- 文件职责：实现 views\LoginView.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import KnowledgeGraphBackdrop from '../components/visual/KnowledgeGraphBackdrop.vue'

const authStore = useAuthStore()
const route = useRoute()
const router = useRouter()
const username = ref('')
const password = ref('')
const remember = ref(false)
const loading = ref(false)
const errorMessage = ref('')

async function submit() {
  if (!username.value.trim() || !password.value) {
    errorMessage.value = '请输入用户名和密码'
    return
  }

  loading.value = true
  errorMessage.value = ''

  try {
    await authStore.login(username.value.trim(), password.value, remember.value)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/chat'
    await router.replace(redirect)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '登录失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="starfield relative flex min-h-screen items-center justify-center overflow-hidden px-4 py-10">
    <KnowledgeGraphBackdrop />
    <div class="orbit orbit-one"></div>
    <div class="orbit orbit-two"></div>
    <section class="glass-panel relative z-10 grid w-full max-w-5xl overflow-hidden rounded-[2rem] lg:grid-cols-[1.1fr_0.9fr]">
      <div class="hidden min-h-[620px] flex-col justify-between p-12 text-white lg:flex">
        <div class="brand-mark"><span>✦</span></div>
        <div>
          <p class="mb-4 text-xs font-semibold uppercase tracking-[0.35em] text-cyan-300">Knowledge Graph Intelligence</p>
          <h1 class="max-w-lg text-5xl font-semibold leading-tight tracking-tight">让知识彼此连接，让答案清晰可见。</h1>
          <p class="mt-6 max-w-md text-base leading-8 text-slate-300">星图连接散落的信息、概念与线索，在知识网络中发现清晰路径</p>
        </div>
        <div class="flex items-center gap-3 text-sm text-slate-400"><span class="status-dot"></span> 智能服务在线</div>
      </div>

      <div class="auth-form-panel p-7 sm:p-10 lg:p-12">
        <div class="mb-9">
          <div class="mb-5 flex items-center gap-3 lg:hidden">
            <div class="brand-mark brand-mark-small"><span>✦</span></div>
            <span class="text-lg font-semibold text-cyan-50">星图</span>
          </div>
          <p class="text-sm font-medium text-cyan-400">欢迎回来</p>
          <h2 class="mt-2 text-3xl font-semibold tracking-tight text-white">登录星图</h2>
          <p class="mt-3 text-sm text-stone-400">有问题，问星图</p>
        </div>

        <form class="space-y-5" @submit.prevent="submit">
          <label class="block">
            <span class="mb-2 block text-sm font-medium text-stone-300">用户名</span>
            <input v-model="username" autocomplete="username" class="starmap-input" placeholder="请输入用户名" />
          </label>
          <label class="block">
            <span class="mb-2 block text-sm font-medium text-stone-300">密码</span>
            <input v-model="password" type="password" autocomplete="current-password" class="starmap-input" placeholder="请输入密码" />
          </label>
          <label class="flex items-center gap-2 text-sm text-stone-400">
            <input v-model="remember" type="checkbox" class="h-4 w-4 rounded border-stone-600 accent-cyan-500" />
            记住登录
          </label>
          <p v-if="errorMessage" class="rounded-xl border border-red-100 bg-red-50 px-3 py-2 text-sm text-red-600">{{ errorMessage }}</p>
          <button :disabled="loading" class="starmap-primary-button w-full">
            {{ loading ? '正在进入星图...' : '进入星图' }}
          </button>
        </form>

        <p class="mt-7 text-center text-sm text-stone-500">
          还没有账号？
          <RouterLink to="/register" class="font-medium text-cyan-400 hover:text-cyan-300">创建账号</RouterLink>
        </p>
      </div>
    </section>
  </main>
</template>
