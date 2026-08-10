/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.auth.dto;

import com.javaai.langchain4j.user.entity.User;

public record UserResponse(Long id, String username, String nickname, String role) {

  public static UserResponse from(User user) {
    return new UserResponse(user.getId(), user.getUsername(), user.getNickname(), user.getRole());
  }
}
