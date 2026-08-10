/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.skill;

import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.contract.VersionedContract;

public record SkillDescriptor(
    String id, String kind, String version, String category, TaskType taskType, String description)
    implements VersionedContract {}
