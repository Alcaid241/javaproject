/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.javaai.langchain4j.user.entity.User;
import com.javaai.langchain4j.user.mapper.UserMapper;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class UserService {

  private final UserMapper userMapper;

  public UserService(UserMapper userMapper) {
    this.userMapper = userMapper;
  }

  public Optional<User> findById(Long id) {
    return Optional.ofNullable(userMapper.selectById(id));
  }

  public Optional<User> findByUsername(String username) {
    LambdaQueryWrapper<User> query = new LambdaQueryWrapper<>();
    query.eq(User::getUsername, username);
    return Optional.ofNullable(userMapper.selectOne(query));
  }

  public boolean usernameExists(String username) {
    LambdaQueryWrapper<User> query = new LambdaQueryWrapper<>();
    query.eq(User::getUsername, username);
    return userMapper.selectCount(query) > 0;
  }

  public User save(User user) {
    userMapper.insert(user);
    return user;
  }
}
