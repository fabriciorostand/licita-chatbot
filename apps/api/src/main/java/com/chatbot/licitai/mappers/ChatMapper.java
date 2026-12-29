package com.chatbot.licitai.mappers;

import com.chatbot.licitai.domains.chat.ChatEntity;
import com.chatbot.licitai.domains.chat.dtos.ChatRequest;
import com.chatbot.licitai.domains.chat.dtos.ChatResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ChatMapper {

    ChatEntity toEntity(ChatRequest request);

    @Mapping(target = "chatId", source = "id")
    ChatResponse toResponse(ChatEntity entity);

}
