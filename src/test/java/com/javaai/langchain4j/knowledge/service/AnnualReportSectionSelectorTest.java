package com.javaai.langchain4j.knowledge.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnnualReportSectionSelectorTest {
    private final AnnualReportSectionSelector selector = new AnnualReportSectionSelector();

    @Test
    void keepsOnlyAccountingAndManagementSections() {
        String text = """
                目录
                第二节 会计数据和指标 ........ 12
                第三节 管理层讨论与分析 ........ 25
                第一节 公司简介
                这部分必须跳过。%s
                第二节 会计数据和指标
                营业收入100亿元，净利润20亿元。%s
                第三节 管理层讨论与分析
                管理层认为收入增长主要来自零售业务。%s
                第四节 公司治理
                董事和监事信息必须跳过。%s
                """.formatted("甲".repeat(600), "乙".repeat(1500), "丙".repeat(1800), "丁".repeat(600));

        var result = selector.select(text);

        assertThat(result.text()).contains("营业收入100亿元", "收入增长主要来自零售业务");
        assertThat(result.text()).doesNotContain("这部分必须跳过", "董事和监事信息必须跳过");
        assertThat(result.selectedCharacters()).isLessThan(result.originalCharacters());
    }

    @Test
    void refusesToParseTheWholeDocumentWhenTargetSectionsAreMissing() {
        assertThatThrownBy(() -> selector.select("只有公司简介和公司治理"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("未能从目录和正文定位");
    }
}
