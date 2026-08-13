package com.javaai.langchain4j.knowledge.visualization;

import com.javaai.langchain4j.knowledge.dto.KnowledgeGraphVisualizationResponse;
import java.util.*;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Component;

@Component
public class LlmWikiGraphVisualizationProvider implements KnowledgeGraphVisualizationProvider {
  private final Neo4jClient neo4j;
  public LlmWikiGraphVisualizationProvider(Neo4jClient neo4j) { this.neo4j = neo4j; }
  @Override public String graphSpace() { return "llm-wiki"; }

  @Override
  public KnowledgeGraphVisualizationResponse getGraph(Long userId, UUID selected) {
    String documentFilter = selected == null ? "" : selected.toString();
    Collection<Map<String,Object>> rows = neo4j.query("""
        MATCH (d:LlmWikiDocument)-[:PUBLISHED_BY]->(b:LlmWikiBank)
        WHERE $documentId='' OR d.id=$documentId
        MATCH (d)-[:FOR_PERIOD]->(p:LlmWikiReportingPeriod)
        MATCH (d)-[:CONTAINS_FACT]->(f:LlmWikiExtractedFact)<-[:HAS_VALUE]-(m:LlmWikiMetric)
        RETURN d.id AS documentId,d.fileName AS documentName,b.id AS bankId,b.name AS bankName,
               p.id AS periodId,p.year AS reportYear,m.id AS metricId,m.name AS metricName,
               f.sourceMetricName AS sourceMetricName,
               f.id AS factId,f.value AS value,f.unit AS unit,f.scope AS scope,f.page AS page,
               f.evidence AS evidence,f.status AS status,f.requirementsHash AS requirementsHash
        LIMIT 500
        """).bind(documentFilter).to("documentId").fetch().all();
    Map<String,KnowledgeGraphVisualizationResponse.Node> nodes = new LinkedHashMap<>();
    Map<String,KnowledgeGraphVisualizationResponse.Edge> edges = new LinkedHashMap<>();
    for (Map<String,Object> row : rows) append(row,nodes,edges);
    int documents=(int)nodes.values().stream().filter(n->"DOCUMENT".equals(n.type())).count();
    return new KnowledgeGraphVisualizationResponse(List.copyOf(nodes.values()),List.copyOf(edges.values()),
        documents,nodes.size()-documents,edges.size());
  }

  private void append(Map<String,Object> r, Map<String,KnowledgeGraphVisualizationResponse.Node> nodes,
      Map<String,KnowledgeGraphVisualizationResponse.Edge> edges) {
    String doc="document:"+text(r.get("documentId")), bank="bank:"+text(r.get("bankId"));
    String period="period:"+text(r.get("periodId")), metric="metric:"+text(r.get("metricId"));
    String fact="metric-value:"+text(r.get("factId")), name=text(r.get("metricName"));
    String display=text(r.get("value"))+text(r.get("unit")), documentName=text(r.get("documentName"));
    nodes.putIfAbsent(doc,new KnowledgeGraphVisualizationResponse.Node(doc,documentName,"DOCUMENT","LLM-Wiki来源文档",documentName));
    nodes.putIfAbsent(bank,new KnowledgeGraphVisualizationResponse.Node(bank,text(r.get("bankName")),"BANK","年报披露银行",documentName));
    nodes.putIfAbsent(period,new KnowledgeGraphVisualizationResponse.Node(period,text(r.get("reportYear"))+"年","REPORTING_PERIOD","报告年度",documentName));
    nodes.putIfAbsent(metric,new KnowledgeGraphVisualizationResponse.Node(metric,name,"METRIC","约束提示词要求的指标",documentName));
    Map<String,Object> properties=new LinkedHashMap<>();
    properties.put("标准指标名称",name); properties.put("原文指标名称",text(r.get("sourceMetricName")));
    properties.put("数值",display); properties.put("统计口径",text(r.get("scope")));
    properties.put("报告年度",text(r.get("reportYear"))); properties.put("PDF页码",r.get("page"));
    properties.put("原文证据",text(r.get("evidence"))); properties.put("抽取状态",text(r.get("status")));
    properties.put("约束版本",text(r.get("requirementsHash")));
    nodes.put(fact,new KnowledgeGraphVisualizationResponse.Node(fact,display,"METRIC_VALUE","LLM-Wiki限定抽取事实",documentName,properties));
    edge(edges,doc,bank,"PUBLISHED_BY","该文档所属银行",documentName);
    edge(edges,doc,period,"FOR_PERIOD","该文档报告年度",documentName);
    edge(edges,doc,fact,"CONTAINS_FACT",text(r.get("evidence")),documentName);
    edge(edges,metric,fact,"HAS_VALUE","该指标的年报披露值",documentName);
  }
  private void edge(Map<String,KnowledgeGraphVisualizationResponse.Edge> edges,String from,String to,String type,String evidence,String doc){
    String id=from+":"+type+":"+to; edges.putIfAbsent(id,new KnowledgeGraphVisualizationResponse.Edge(id,from,to,type,evidence,doc));
  }
  private String text(Object value){return value==null?"":String.valueOf(value);}
}
