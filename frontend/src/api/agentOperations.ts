/** 文件职责：封装对应后端接口的请求、响应类型和错误传播。 */
import { authorizedFetch, readApiData } from './http'

export interface PromptDescriptor { id:string; version:string; resource:string; purpose:string }
export interface PromptRelease { promptId:string; version:string; content:string; status:string; changeNote?:string; createdAt:string; activatedAt?:string }
export interface ReflectionRecommendation { code:string; priority:string; targetModule:string; reason:string; proposedAction:string }
export interface ReflectionReport { id:string; windowStart:string; windowEnd:string; metrics:Record<string,number>; recommendations:ReflectionRecommendation[]; status:string; createdAt:string }

export async function getActivePrompts(){return readApiData<PromptDescriptor[]>(await authorizedFetch('/api/agent/prompts/active'))}
export async function getPromptReleases(){return readApiData<PromptRelease[]>(await authorizedFetch('/api/agent/prompts/releases'))}
export async function createPromptRelease(input:{promptId:string;version:string;content:string;changeNote:string}){return readApiData<PromptRelease>(await authorizedFetch('/api/agent/prompts/releases',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(input)}))}
export async function activatePrompt(promptId:string,version:string){return readApiData<PromptRelease>(await authorizedFetch(`/api/agent/prompts/releases/${encodeURIComponent(promptId)}/${encodeURIComponent(version)}/activate`,{method:'POST'}))}
export async function rollbackPrompt(promptId:string,version:string){return readApiData<PromptRelease>(await authorizedFetch(`/api/agent/prompts/releases/${encodeURIComponent(promptId)}/${encodeURIComponent(version)}/rollback`,{method:'POST'}))}
export async function getLatestReflection(){return readApiData<ReflectionReport|null>(await authorizedFetch('/api/agent/reflection/latest'))}
export async function runReflection(windowDays=7){return readApiData<ReflectionReport>(await authorizedFetch(`/api/agent/reflection/run?windowDays=${windowDays}`,{method:'POST'}))}
