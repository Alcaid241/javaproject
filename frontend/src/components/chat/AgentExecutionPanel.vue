<!-- 文件职责：实现 components\chat\AgentExecutionPanel.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { AgentTaskDetails, AgentTaskEvent } from '../../api/agent'

const props = defineProps<{ task: AgentTaskDetails | null; events: AgentTaskEvent[]; running: boolean }>()
defineEmits<{ cancel: [] }>()

const open = ref(false)
watch(() => props.task?.id, () => { open.value = false })
const reasoningEvents = computed(() => props.events.filter(event =>
  event.type === 'STEP_REASONING' || event.type === 'REACT_THOUGHT'))
const executionEvents = computed(() => props.events.filter(event =>
  event.type !== 'STEP_REASONING' && event.type !== 'REACT_THOUGHT'))
const eventLabel: Record<string, string> = {
  TASK_CREATED: '任务创建',
  PLAN_CREATED: '计划生成',
  STEP_STARTED: '开始执行',
  SKILL_COMPLETED: '能力完成',
  STEP_RETRYING: '正在重试',
  STEP_FAILED: '执行失败',
  REACT_ACTION: 'ReAct 行动',
  REACT_OBSERVATION: 'ReAct 观察',
  PLAN_REVISED: '计划调整',
  BUDGET_EXHAUSTED: '预算熔断',
  SKILL_CANDIDATE_EVALUATED: 'Skill 价值评估',
  ANSWER_GENERATING: '正在组织回答',
  TASK_COMPLETED: '任务完成',
  TASK_CANCELLED: '任务取消',
}
</script>

<template>
  <section v-if="task" class="mx-4 mt-3 rounded-2xl border border-cyan-300/15 bg-black/20 px-4 py-3 sm:mx-6">
    <button class="flex w-full items-center justify-between text-left" @click="open = !open">
      <span class="text-sm font-medium text-cyan-100">Agent 执行状态 · {{ task.completedSteps }}/{{ task.totalSteps }}</span>
      <span class="text-xs text-stone-500">{{ open ? '收起' : '展开' }}</span>
    </button>

    <div v-if="open" class="mt-3 space-y-2">
      <div class="h-1.5 overflow-hidden rounded-full bg-white/5">
        <i class="block h-full bg-cyan-400/70" :style="{ width: `${task.totalSteps ? task.completedSteps / task.totalSteps * 100 : 0}%` }" />
      </div>

      <div v-if="reasoningEvents.length" class="rounded-xl border border-sky-300/10 bg-sky-300/5 px-3 py-2.5">
        <p class="mb-2 text-[11px] font-medium tracking-wide text-sky-200/70">执行思路摘要</p>
        <div class="space-y-2 text-xs leading-5 text-stone-400">
          <div v-for="(event, index) in reasoningEvents" :key="`${event.timestamp}-reason-${index}`">
            <p>{{ event.message }}</p>
            <p v-if="event.data.skillId" class="mt-0.5 text-[11px] text-stone-600">
              Skill: {{ event.data.skillId }}<template v-if="event.data.skillVersion"> @ {{ event.data.skillVersion }}</template>
            </p>
          </div>
        </div>
      </div>

      <p class="pt-1 text-[11px] font-medium tracking-wide text-stone-600">执行记录</p>
      <div class="max-h-40 space-y-1 overflow-y-auto text-xs text-stone-400">
        <div v-for="(event, index) in executionEvents" :key="`${event.timestamp}-${index}`" class="flex gap-2">
          <span class="shrink-0 text-cyan-400/70">{{ eventLabel[event.type] || event.type }}</span>
          <p class="min-w-0">
            {{ event.message }}
            <span v-if="event.data.skillId" class="ml-1 text-[11px] text-stone-600">[{{ event.data.skillId }}]</span>
            <span v-if="event.data.durationMs !== undefined" class="ml-1 text-[11px] text-stone-600">{{ event.data.durationMs }} ms</span>
            <span v-if="event.data.estimatedTokens !== undefined" class="ml-1 text-[11px] text-stone-600">~{{ event.data.estimatedTokens }} tokens</span>
          </p>
        </div>
      </div>

      <button v-if="running" class="rounded-lg border border-red-300/15 px-2.5 py-1 text-xs text-red-300/75" @click="$emit('cancel')">
        取消任务
      </button>
    </div>
  </section>
</template>
