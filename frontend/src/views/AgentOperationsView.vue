<!-- 文件职责：实现 views\AgentOperationsView.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { onMounted, ref } from 'vue'
import KnowledgeSidebar from '../components/knowledge/KnowledgeSidebar.vue'
import KnowledgeGraphBackdrop from '../components/visual/KnowledgeGraphBackdrop.vue'
import { activatePrompt, createPromptRelease, getActivePrompts, getLatestReflection, getPromptReleases, rollbackPrompt, runReflection } from '../api/agentOperations'
import type { PromptDescriptor, PromptRelease, ReflectionReport } from '../api/agentOperations'

const prompts=ref<PromptDescriptor[]>([])
const releases=ref<PromptRelease[]>([])
const reflection=ref<ReflectionReport|null>(null)
const loading=ref(false)
const message=ref('')
const candidate=ref({promptId:'',version:'',content:'',changeNote:''})

async function refresh(){
  loading.value=true;message.value=''
  try{[prompts.value,releases.value,reflection.value]=await Promise.all([getActivePrompts(),getPromptReleases(),getLatestReflection()])}
  catch(error){message.value=error instanceof Error?error.message:'加载运行中心失败'}finally{loading.value=false}
}
async function evaluate(){loading.value=true;try{reflection.value=await runReflection(7);message.value='已生成最新 Reflection 候选报告'}catch(error){message.value=error instanceof Error?error.message:'Reflection 执行失败'}finally{loading.value=false}}
async function activate(item:PromptRelease,rollback=false){
  if(!window.confirm(`${rollback?'回滚':'激活'} ${item.promptId}@${item.version}？`))return
  loading.value=true;try{await (rollback?rollbackPrompt:activatePrompt)(item.promptId,item.version);await refresh()}catch(error){message.value=error instanceof Error?error.message:'Prompt 操作失败'}finally{loading.value=false}
}
async function createCandidate(){
  loading.value=true;message.value=''
  try{await createPromptRelease(candidate.value);candidate.value={promptId:'',version:'',content:'',changeNote:''};await refresh();message.value='Prompt 候选版本已创建，未激活'}
  catch(error){message.value=error instanceof Error?error.message:'创建 Prompt 候选版本失败'}finally{loading.value=false}
}
onMounted(refresh)
</script>

<template>
  <main class="chat-cosmos knowledge-cosmos flex h-screen overflow-hidden text-stone-100">
    <KnowledgeGraphBackdrop subtle />
    <KnowledgeSidebar active="operations" />
    <section class="min-w-0 flex-1 overflow-y-auto px-5 py-7 sm:px-8">
      <div class="mx-auto max-w-6xl space-y-6">
        <header class="flex flex-wrap items-center justify-between gap-4">
          <div><h1 class="text-xl font-semibold text-white">Agent 运行中心</h1><p class="mt-1 text-sm text-stone-500">Prompt 版本、Reflection 指标与受控发布</p></div>
          <button class="rounded-xl border border-cyan-300/20 bg-cyan-300/10 px-4 py-2 text-sm text-cyan-100 disabled:opacity-40" :disabled="loading" @click="evaluate">生成 7 天 Reflection</button>
        </header>
        <p v-if="message" class="rounded-xl border border-cyan-300/15 bg-cyan-300/5 px-4 py-3 text-sm text-cyan-100/80">{{ message }}</p>

        <section class="knowledge-panel p-5">
          <h2 class="text-sm font-semibold">当前 Prompt 模块</h2>
          <div class="mt-4 grid gap-3 md:grid-cols-2">
            <div v-for="prompt in prompts" :key="prompt.id" class="rounded-xl border border-white/7 bg-black/15 p-4">
              <div class="flex justify-between gap-3"><strong class="text-sm text-stone-200">{{ prompt.id }}</strong><span class="text-xs text-cyan-300">v{{ prompt.version }}</span></div>
              <p class="mt-2 text-xs text-stone-500">{{ prompt.purpose }}</p>
              <p class="mt-1 truncate text-[11px] text-stone-700">{{ prompt.resource }}</p>
            </div>
          </div>
        </section>

        <section class="knowledge-panel p-5">
          <div class="flex items-center justify-between"><h2 class="text-sm font-semibold">Reflection 候选报告</h2><span v-if="reflection" class="text-xs text-stone-600">{{ reflection.status }}</span></div>
          <div v-if="reflection" class="mt-4 space-y-3">
            <div class="grid gap-2 sm:grid-cols-3"><div v-for="(value,key) in reflection.metrics" :key="key" class="rounded-lg bg-white/4 p-3"><p class="text-[11px] text-stone-600">{{ key }}</p><strong class="mt-1 block text-cyan-100">{{ typeof value==='number'?Number(value).toFixed(3):value }}</strong></div></div>
            <article v-for="item in reflection.recommendations" :key="item.code" class="rounded-xl border border-white/7 p-4"><div class="flex gap-2"><span class="text-xs text-cyan-300">{{ item.priority }}</span><strong class="text-sm">{{ item.targetModule }}</strong></div><p class="mt-2 text-xs text-stone-400">{{ item.reason }}</p><p class="mt-1 text-xs text-stone-600">{{ item.proposedAction }}</p></article>
          </div><p v-else class="mt-4 text-sm text-stone-600">还没有 Reflection 报告</p>
        </section>

        <section class="knowledge-panel p-5">
          <h2 class="text-sm font-semibold">创建 Prompt 候选版本</h2>
          <div class="mt-4 grid gap-3 sm:grid-cols-2">
            <select v-model="candidate.promptId" class="rounded-xl border border-white/10 bg-black/30 px-3 py-2 text-sm text-stone-200"><option value="" disabled>选择 Prompt 模块</option><option v-for="prompt in prompts" :key="prompt.id" :value="prompt.id">{{ prompt.id }}</option></select>
            <input v-model="candidate.version" class="rounded-xl border border-white/10 bg-black/30 px-3 py-2 text-sm" placeholder="版本，例如 2.1.0" />
            <input v-model="candidate.changeNote" class="rounded-xl border border-white/10 bg-black/30 px-3 py-2 text-sm sm:col-span-2" placeholder="变更说明" />
            <textarea v-model="candidate.content" class="min-h-40 rounded-xl border border-white/10 bg-black/30 px-3 py-2 font-mono text-xs leading-5 sm:col-span-2" placeholder="Prompt 完整内容" />
          </div>
          <button class="mt-3 rounded-lg border border-cyan-300/20 px-3 py-2 text-xs text-cyan-200 disabled:opacity-40" :disabled="loading||!candidate.promptId||!candidate.version||!candidate.content" @click="createCandidate">保存为候选版本</button>
        </section>

        <section class="knowledge-panel p-5">
          <h2 class="text-sm font-semibold">Prompt 发布历史</h2>
          <div class="mt-4 space-y-2">
            <div v-for="item in releases" :key="`${item.promptId}-${item.version}`" class="flex flex-wrap items-center gap-3 rounded-xl border border-white/7 p-3">
              <strong class="text-sm">{{ item.promptId }}@{{ item.version }}</strong><span class="text-xs" :class="item.status==='ACTIVE'?'text-emerald-300':'text-stone-500'">{{ item.status }}</span><span class="min-w-0 flex-1 text-xs text-stone-600">{{ item.changeNote }}</span>
              <button v-if="item.status==='CANDIDATE'" class="text-xs text-cyan-300" @click="activate(item)">激活</button><button v-if="item.status==='ARCHIVED'" class="text-xs text-sky-300" @click="activate(item,true)">回滚到此版本</button>
            </div><p v-if="!releases.length" class="text-sm text-stone-600">暂无数据库候选版本，当前使用 classpath 基线。</p>
          </div>
        </section>
      </div>
    </section>
  </main>
</template>
