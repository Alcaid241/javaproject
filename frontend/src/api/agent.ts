/** 文件职责：封装对应后端接口的请求、响应类型和错误传播。 */
import { authorizedFetch, readApiData } from './http'

export type AgentEventType = 'TASK_CREATED'|'PLAN_CREATED'|'STEP_REASONING'|'STEP_STARTED'|'SKILL_COMPLETED'|'STEP_RETRYING'|'STEP_FAILED'|'REACT_THOUGHT'|'REACT_ACTION'|'REACT_OBSERVATION'|'PLAN_REVISED'|'BUDGET_EXHAUSTED'|'SKILL_CANDIDATE_EVALUATED'|'ANSWER_GENERATING'|'ANSWER_CHUNK'|'TASK_COMPLETED'|'TASK_CANCELLED'
export interface AgentTaskEvent { taskId:string; type:AgentEventType; stepId?:string; message:string; data:Record<string,unknown>; timestamp:string }
export interface AgentTaskDetails { id:string; status:string; currentStep?:string; totalSteps:number; completedSteps:number; plan:unknown; observations:unknown; error?:string; finalAnswer?:string }
export interface AgentCapability { id:string; kind:'SKILL_TOOL'; version:string; category:string; taskType:string; description:string }

export async function createAgentTask(memoryId:number,message:string) {
  const response=await authorizedFetch('/api/agent/tasks',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({memoryId,message})})
  return readApiData<{taskId:string;status:string}>(response)
}
export async function getAgentTask(id:string){const r=await authorizedFetch(`/api/agent/tasks/${id}`);return readApiData<AgentTaskDetails>(r)}
export async function waitForAgentTask(id:string,signal:AbortSignal,pollIntervalMs=500){
  while(true){
    if(signal.aborted)throw new DOMException('Task wait aborted','AbortError')
    const task=await getAgentTask(id)
    const failedOrCancelled=['FAILED','CANCELLED'].includes(task.status)
    const answerReady=['COMPLETED','PARTIAL'].includes(task.status)&&Boolean(task.finalAnswer?.trim())
    if(failedOrCancelled||answerReady)return task
    await new Promise<void>((resolve,reject)=>{
      const onAbort=()=>{clearTimeout(timeout);reject(new DOMException('Task wait aborted','AbortError'))}
      const timeout=setTimeout(()=>{signal.removeEventListener('abort',onAbort);resolve()},pollIntervalMs)
      signal.addEventListener('abort',onAbort,{once:true})
    })
  }
}
export async function cancelAgentTask(id:string){const r=await authorizedFetch(`/api/agent/tasks/${id}/cancel`,{method:'POST'});return readApiData<null>(r)}
export async function listAgentCapabilities(){const r=await authorizedFetch('/api/agent/capabilities');return readApiData<AgentCapability[]>(r)}
export async function streamAgentEvents(id:string,signal:AbortSignal,onEvent:(event:AgentTaskEvent)=>void){
  const response=await authorizedFetch(`/api/agent/tasks/${id}/events`,{headers:{Accept:'text/event-stream'},signal})
  if(!response.ok||!response.body)throw new Error(`任务事件连接失败：${response.status}`)
  const reader=response.body.getReader();const decoder=new TextDecoder();let pending=''
  const terminalEvents:AgentEventType[]=['TASK_COMPLETED','TASK_CANCELLED']
  try {
    while(true){const {done,value}=await reader.read();if(done)break;pending+=decoder.decode(value,{stream:true});
      const blocks=pending.split(/\r?\n\r?\n/);pending=blocks.pop()??''
      for(const block of blocks){
        const data=block.split(/\r?\n/).find(line=>line.startsWith('data:'))?.slice(5).trim()
        if(!data)continue
        const event=JSON.parse(data) as AgentTaskEvent
        onEvent(event)
        const terminalFailure=event.type==='STEP_FAILED'&&!event.stepId
        if(terminalEvents.includes(event.type)||terminalFailure){
          await reader.cancel('agent task reached terminal state')
          return
        }
      }
    }
  } finally {
    reader.releaseLock()
  }
}
