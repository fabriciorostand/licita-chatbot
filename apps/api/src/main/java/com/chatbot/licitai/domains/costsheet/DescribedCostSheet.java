package com.chatbot.licitai.domains.costsheet;

import com.chatbot.licitai.domains.uploadedfile.UploadedFileEntity;

public record DescribedCostSheet(UploadedFileEntity uploadedFile, String description) {
}
