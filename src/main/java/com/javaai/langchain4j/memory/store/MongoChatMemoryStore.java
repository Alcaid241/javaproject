/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.memory.store;

import com.javaai.langchain4j.memory.entity.ChatMemoryDocument;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

@Component
public class MongoChatMemoryStore implements ChatMemoryStore {

  @Autowired private MongoTemplate mongoTemplate;

  @Override
  public List<ChatMessage> getMessages(Object memoryId) {

    Criteria criteria = Criteria.where("memoryId").is(memoryId);
    Query query = new Query(criteria);
    ChatMemoryDocument chatMessages = mongoTemplate.findOne(query, ChatMemoryDocument.class);
    if (chatMessages == null) {
      return new LinkedList<>();
    }
    String contentJson = chatMessages.getContent();
    return ChatMessageDeserializer.messagesFromJson(contentJson);
  }

  @Override
  public synchronized void updateMessages(Object memoryId, List<ChatMessage> list) {

    Criteria criteria = Criteria.where("memoryId").is(memoryId);
    Query query = new Query(criteria);
    List<ChatMessage> completeHistory = mergeHistory(getMessages(memoryId), list);
    Update update = new Update();
    update.set("content", ChatMessageSerializer.messagesToJson(completeHistory));
    mongoTemplate.upsert(query, update, ChatMemoryDocument.class);
  }

  public synchronized void appendExchange(
      Object memoryId, String userMessage, String assistantMessage) {
    List<ChatMessage> messages = new ArrayList<>(getMessages(memoryId));
    messages.add(UserMessage.from(userMessage));
    messages.add(AiMessage.from(assistantMessage));
    updateMessages(memoryId, messages);
  }

  /**
   * MessageWindowChatMemory writes its retained window back to the store. Preserve the MongoDB
   * history by finding the overlap with that window and appending only new messages.
   */
  List<ChatMessage> mergeHistory(List<ChatMessage> existing, List<ChatMessage> incoming) {
    if (incoming == null || incoming.isEmpty())
      return existing == null ? List.of() : List.copyOf(existing);
    if (existing == null || existing.isEmpty()) return List.copyOf(incoming);
    int maxOverlap = Math.min(existing.size(), incoming.size());
    for (int overlap = maxOverlap; overlap > 0; overlap--) {
      boolean matches = true;
      for (int index = 0; index < overlap; index++) {
        if (!same(existing.get(existing.size() - overlap + index), incoming.get(index))) {
          matches = false;
          break;
        }
      }
      if (matches) {
        List<ChatMessage> merged = new ArrayList<>(existing);
        merged.addAll(incoming.subList(overlap, incoming.size()));
        return List.copyOf(merged);
      }
    }
    List<ChatMessage> merged = new ArrayList<>(existing);
    merged.addAll(incoming);
    return List.copyOf(merged);
  }

  private boolean same(ChatMessage left, ChatMessage right) {
    return ChatMessageSerializer.messagesToJson(List.of(left))
        .equals(ChatMessageSerializer.messagesToJson(List.of(right)));
  }

  @Override
  public void deleteMessages(Object memoryId) {
    Criteria criteria = Criteria.where("memoryId").is(memoryId);
    Query query = new Query(criteria);
    mongoTemplate.remove(query, ChatMemoryDocument.class);
  }
}
