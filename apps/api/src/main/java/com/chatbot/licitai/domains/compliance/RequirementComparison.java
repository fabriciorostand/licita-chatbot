package com.chatbot.licitai.domains.compliance;

import com.chatbot.licitai.domains.requirement.RequirementEntity;

public record RequirementComparison(RequirementEntity requirement, ComplianceSituation situation, String reason) {
}
