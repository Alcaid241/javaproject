/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 50, message = "用户名长度必须为 3 到 50 个字符")
        @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "用户名只能包含字母、数字和下划线")
        String username,
    @NotBlank(message = "密码不能为空") @Size(min = 8, max = 72, message = "密码长度必须为 8 到 72 个字符")
        String password,
    @Size(max = 50, message = "昵称不能超过 50 个字符") String nickname) {}
