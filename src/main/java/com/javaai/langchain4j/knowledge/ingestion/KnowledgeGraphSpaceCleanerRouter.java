package com.javaai.langchain4j.knowledge.ingestion;

import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class KnowledgeGraphSpaceCleanerRouter {
  private final Map<String,KnowledgeGraphSpaceCleaner> cleaners;
  public KnowledgeGraphSpaceCleanerRouter(List<KnowledgeGraphSpaceCleaner> cleaners){
    Map<String,KnowledgeGraphSpaceCleaner> indexed=new LinkedHashMap<>();
    cleaners.forEach(c->{if(indexed.putIfAbsent(c.graphSpace(),c)!=null)throw new IllegalStateException("Duplicate graph cleaner: "+c.graphSpace());});
    this.cleaners=Map.copyOf(indexed);
  }
  public void deleteDocument(String graphSpace,String documentId){
    KnowledgeGraphSpaceCleaner cleaner=cleaners.get(graphSpace);
    if(cleaner==null)throw new IllegalStateException("Unknown graph space: "+graphSpace);
    cleaner.deleteDocument(documentId);
  }
}
