package com.example.aihire.mapper;

import com.example.aihire.dto.response.UserResponse;
import com.example.aihire.entity.User;
import org.springframework.stereotype.Component;

/**
 * User entity'sini API yanıtına çevirir.
 * Mapper'lar elle yazılmıştır (MapStruct gibi kod üreticiler kullanılmaz); böylece
 * hangi alanın dışarı verildiği tek bakışta görülür.
 */
@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getTitle(),
                user.getProfileCvText() != null,
                user.isTalentPoolConsent(),
                user.getCreatedAt());
    }
}
