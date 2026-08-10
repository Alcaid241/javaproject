<!-- 文件职责：实现 views\RegisterView.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import KnowledgeGraphBackdrop from '../components/visual/KnowledgeGraphBackdrop.vue'

const authStore = useAuthStore()
const router = useRouter()
const username = ref('')
const nickname = ref('')
const password = ref('')
const confirmPassword = ref('')
const loading = ref(false)
const errorMessage = ref('')

async function submit() {
  if (password.value !== confirmPassword.value) {
    errorMessage.value = '两次输入的密码不一致'
    return
  }

  loading.value = true
  errorMessage.value = ''

  try {
    await authStore.register(username.value.trim(), password.value, nickname.value.trim())
    await router.replace({ name: 'login' })
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '注册失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="starfield relative flex min-h-screen items-center justify-center overflow-hidden px-4 py-8">
    <KnowledgeGraphBackdrop />
    <div class="orbit orbit-one"></div>
    <section class="glass-panel auth-form-panel relative z-10 w-full max-w-lg rounded-[2rem] p-7 sm:p-10">
      <div class="mb-7 flex items-center gap-4">
        <div class="brand-mark brand-mark-small"><span>✦</span></div>
        <div>
          <p class="text-sm font-medium text-cyan-400">加入星图</p>
          <h1 class="text-2xl font-semibold text-white">创建你的账号</h1>
        </div>
      </div>
      <p class="mb-7 text-sm text-stone-400">从这里开始你的智能探索</p>

      <form class="mt-7 space-y-4" @submit.prevent="submit">
        <input v-model="username" required minlength="3" maxlength="50" autocomplete="username" class="starmap-input" placeholder="用户名（字母、数字、下划线）" />
        <input v-model="nickname" maxlength="50" class="starmap-input" placeholder="昵称（选填）" />
        <input v-model="password" required minlength="8" maxlength="72" type="password" autocomplete="new-password" class="starmap-input" placeholder="密码（至少 8 位）" />
        <input v-model="confirmPassword" required type="password" autocomplete="new-password" class="starmap-input" placeholder="再次输入密码" />
        <p v-if="errorMessage" class="rounded-xl bg-red-50 px-3 py-2 text-sm text-red-600">{{ errorMessage }}</p>
        <button :disabled="loading" class="starmap-primary-button w-full">
          {{ loading ? '正在创建...' : '创建账号' }}
        </button>
      </form>

      <p class="mt-6 text-center text-sm text-stone-500">
        已有账号？
        <RouterLink to="/login" class="font-medium text-cyan-400">返回登录</RouterLink>
      </p>
    </section>
  </main>
</template>
