package com.javaai.langchain4j.memory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.memory.dto.PreferenceUpdateRequest;
import com.javaai.langchain4j.memory.mapper.UserAnalysisPreferenceMapper;
import com.javaai.langchain4j.memory.entity.UserAnalysisPreferenceEntity;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserPreferenceServiceTest {
    @Test
    void storesOnlyExplicitPreferenceFields() {
        UserAnalysisPreferenceMapper mapper = mock(UserAnalysisPreferenceMapper.class);
        UserPreferenceService service = new UserPreferenceService(mapper, new ObjectMapper());

        UserAnalysisPreference result = service.update(7L,
                new PreferenceUpdateRequest(List.of("工商银行", "工商银行"),
                        List.of("不良贷款率"), "table", "deep"));

        assertThat(result.preferredBanks()).containsExactly("工商银行");
        assertThat(result.preferredOutputFormat()).isEqualTo("TABLE");
        assertThat(result.analysisDepth()).isEqualTo("DEEP");
        verify(mapper).insert(any(UserAnalysisPreferenceEntity.class));
    }

    @Test
    void rejectsUnknownPreferenceValues() {
        UserPreferenceService service = new UserPreferenceService(
                mock(UserAnalysisPreferenceMapper.class), new ObjectMapper());
        assertThatThrownBy(() -> service.update(7L,
                new PreferenceUpdateRequest(List.of(), List.of(), "SQL", "DEEP")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
