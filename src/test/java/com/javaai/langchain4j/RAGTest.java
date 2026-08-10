package com.javaai.langchain4j;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.document.parser.TextDocumentParser;
import dev.langchain4j.data.document.parser.apache.tika.ApacheTikaDocumentParser;
import dev.langchain4j.data.document.splitter.DocumentByParagraphSplitter;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.onnx.HuggingFaceTokenizer;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.junit.jupiter.api.Test;


import java.nio.file.FileSystems;
import java.nio.file.PathMatcher;
import java.util.List;

import static dev.langchain4j.store.embedding.EmbeddingStoreIngestor.ingest;

public class RAGTest {

    @Test
    public  void testReadDocument() {

//       Document document = FileSystemDocumentLoader.loadDocument("D:/测试.txt",new TextDocumentParser());
//       System.out.println(document.text());

        //List<Document> documents = FileSystemDocumentLoader.loadDocuments("D:/测试.txt",new TextDocumentParser());

        PathMatcher pathMatcher = FileSystems.getDefault().getPathMatcher("glob:*.txt");
        List<Document> documents = FileSystemDocumentLoader.loadDocuments("D:/knowledge",pathMatcher,new TextDocumentParser());
        for (Document document : documents) {
            System.out.println("==================================");
            System.out.println(document.metadata());
            System.out.println(document.text());
        }

    }

    @Test
    public void teetPDF(){

     Document document=FileSystemDocumentLoader.loadDocument(
             "D:/knowledge/医院详细信息.pdf",
             new ApacheTikaDocumentParser()
     );
     System.out.println(document.metadata());
     System.out.println(document.text());


    }

    @Test
    public void teetReadAndStore(){

     Document document=FileSystemDocumentLoader.loadDocument("D:/knowledge/挂号收费.txt");

        InMemoryEmbeddingStore<TextSegment> embeddingStore=new InMemoryEmbeddingStore<>();

        ingest(document,embeddingStore);

        System.out.println(embeddingStore);

    }


    @Test
    public void teetDocumentParser() {

        Document document = FileSystemDocumentLoader.loadDocument("D:/knowledge/挂号收费.txt");

        InMemoryEmbeddingStore<TextSegment> embeddingStore = new InMemoryEmbeddingStore<>();

        DocumentByParagraphSplitter documentSplitter = new DocumentByParagraphSplitter(
                300,
                30,
                //按token计算
                new HuggingFaceTokenizer());

        EmbeddingStoreIngestor
                .builder()
                .embeddingStore(embeddingStore)
                .documentSplitter(documentSplitter)
                .build()
                .ingest(document);

    }

    @Test
    public void teetTextSegmentParser() {

        String text="这是一个示例文本，用于测试token长度的计算";


        UserMessage userMessage=new UserMessage(text);

        HuggingFaceTokenizer tokenizer=new HuggingFaceTokenizer();
        int count= tokenizer.estimateTokenCountInMessages(List.of(userMessage));
        System.out.println(count);


    }

}
