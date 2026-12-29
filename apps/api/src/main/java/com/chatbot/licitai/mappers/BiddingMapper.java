package com.chatbot.licitai.mappers;

import com.chatbot.licitai.domains.bidding.BiddingDetails;
import com.chatbot.licitai.domains.bidding.BiddingEntity;
import com.chatbot.licitai.domains.bidding.dtos.BiddingResponse;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(componentModel = "spring")
public interface BiddingMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "pncpNumber", ignore = true)
    @Mapping(target = "agencyLevels", source = "agency.levels")
    @Mapping(target = "agencyCity", source = "agency.city")
    @Mapping(target = "agencyState", source = "agency.state")
    @Mapping(target = "uasg", source = "agency.uasg")
    BiddingEntity toEntity(BiddingDetails details);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void copyFilledFields(BiddingEntity source, @MappingTarget BiddingEntity target);

    BiddingResponse toResponse(BiddingEntity entity);

}
