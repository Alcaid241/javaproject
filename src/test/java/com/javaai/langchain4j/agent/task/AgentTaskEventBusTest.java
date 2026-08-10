package com.javaai.langchain4j.agent.task;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
class AgentTaskEventBusTest {
    @Test void replaysVerifiableEventsAfterRefresh() {
        AgentTaskEventBus bus=new AgentTaskEventBus();
        bus.publish(AgentTaskEvent.of("t1",AgentEventType.PLAN_CREATED,null,"计划已创建",Map.of()));
        var events=bus.events("t1").take(1).collectList().block();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).type()).isEqualTo(AgentEventType.PLAN_CREATED);
    }
}
