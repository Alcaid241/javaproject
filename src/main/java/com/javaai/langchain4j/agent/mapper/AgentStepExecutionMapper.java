/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javaai.langchain4j.agent.entity.AgentStepExecutionEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AgentStepExecutionMapper extends BaseMapper<AgentStepExecutionEntity> {}
