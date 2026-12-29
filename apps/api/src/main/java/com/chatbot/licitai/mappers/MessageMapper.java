package com.chatbot.licitai.mappers;

import com.chatbot.licitai.domains.chat.ChatEntity;
import com.chatbot.licitai.domains.message.MessageEntity;
import com.chatbot.licitai.domains.message.MessageSender;
import com.chatbot.licitai.domains.message.dtos.MessageHistoryResponse;
import com.chatbot.licitai.domains.uploadedfile.UploadedFileEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface MessageMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "sentAt", expression = "java(java.time.Instant.now())")
    MessageEntity toEntity(ChatEntity chat, MessageSender sender, String content, List<UploadedFileEntity> files);

    MessageHistoryResponse toResponse(MessageEntity entity);

}
