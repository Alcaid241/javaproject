/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.auth.dto;

public record LoginResponse(
    String accessToken, String tokenType, long expiresIn, UserResponse user) {}
