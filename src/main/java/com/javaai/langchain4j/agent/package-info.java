/**
 * 银行年报 Agent 的感知、规划、技能执行、任务生命周期、韧性和可观测性组件。
 *
 * <p>对外请求应从 {@code agent.controller} 或 {@code agent.task} 进入，领域能力通过 {@code agent.skill}
 * 暴露，避免控制器直接依赖具体技能实现。
 */
package com.javaai.langchain4j.agent;
