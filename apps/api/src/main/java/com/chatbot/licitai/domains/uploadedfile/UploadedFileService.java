package com.chatbot.licitai.domains.uploadedfile;

import com.chatbot.licitai.configs.ai.FileExcerptProperties;
import com.chatbot.licitai.domains.bidding.BiddingService;
import com.chatbot.licitai.domains.costsheet.CostSheetFile;
import com.chatbot.licitai.domains.costsheet.CostSheetReader;
import com.chatbot.licitai.domains.costsheet.CostSheetService;
import com.chatbot.licitai.domains.guard.CostSheetGuard;
import com.chatbot.licitai.domains.guard.InputGuard;
import com.chatbot.licitai.domains.guard.PageGuard;
import com.chatbot.licitai.domains.uploadedfile.chunk.FileChunkIndex;
import com.chatbot.licitai.domains.uploadedfile.dtos.UploadedFileResponse;
import com.chatbot.licitai.domains.uploadedfile.identification.FileIdentifier;
import com.chatbot.licitai.domains.uploadedfile.identification.IdentifiedFile;
import com.chatbot.licitai.domains.uploadedfile.identification.TermsMatcher;
import com.chatbot.licitai.exceptions.SuspiciousFileException;
import com.chatbot.licitai.mappers.UploadedFileMapper;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UploadedFileService {

    private final UploadedFileRepository uploadedFileRepository;
    private final UploadedFileMapper uploadedFileMapper;
    private final PdfReader pdfReader;
    private final InputGuard inputGuard;
    private final PageGuard pageGuard;
    private final CostSheetGuard costSheetGuard;
    private final FileIdentifier fileIdentifier;
    private final BiddingService biddingService;
    private final TermsMatcher termsMatcher;
    private final FileExcerptProperties fileExcerpt;
    private final FileChunkIndex fileChunkIndex;
    private final SignatureDate signatureDate;
    private final CostSheetReader costSheetReader;
    private final CostSheetService costSheetService;

    @Transactional
    public UploadedFileResponse upload(String name, byte[] content) {
        String contentHash = DigestUtils.sha256Hex(content);

        return uploadedFileRepository.findByContentHash(contentHash)
                .map(this::prepare)
                .orElseGet(() -> receive(name, contentHash, content));
    }

    private UploadedFileResponse receive(String name, String contentHash, byte[] content) {
        rejectSuspiciousName(name);

        UploadedFileEntity uploadedFile = read(name, contentHash, content);
        CompletableFuture<Optional<Integer>> suspiciousPage = pageGuard.findSuspiciousPage(contentsOf(uploadedFile));
        UploadedFileResponse response = prepare(uploadedFile);

        suspiciousPage.join()
                .ifPresent(page -> reject(name, page));

        return response;
    }

    private void rejectSuspiciousName(String name) {
        if (inputGuard.blocksFileName(name)) {
            log.warn("File {} rejected: its name looks like a prompt injection", name);

            throw new SuspiciousFileException("O nome do arquivo parece trazer instruções para o assistente");
        }
    }

    private void rejectSuspiciousCostSheet(String name, CostSheetFile file) {
        if (costSheetGuard.blocks(file.text())) {
            log.warn("Cost sheet {} rejected: its cells look like a prompt injection", name);

            throw new SuspiciousFileException("A planilha parece trazer instruções para o assistente");
        }
    }

    private void reject(String name, int page) {
        log.warn("PDF {} rejected: page {} looks like a prompt injection", name, page);

        throw new SuspiciousFileException("O PDF parece trazer instruções para o assistente");
    }

    private UploadedFileResponse prepare(UploadedFileEntity uploadedFile) {
        CompletableFuture<Optional<IdentifiedFile>> identification = identify(uploadedFile);
        UploadedFileEntity savedFile = uploadedFileRepository.saveAndFlush(uploadedFile);

        if (!savedFile.isCostSheet()) {
            fileChunkIndex.addIfMissing(savedFile);
        }

        Mono.fromFuture(identification)
                .block()
                .ifPresent(identified -> classify(savedFile, identified));

        return uploadedFileMapper.toResponse(savedFile);
    }

    @Transactional
    public List<UploadedFileEntity> linkTermsInChat(UUID chatId) {
        List<UploadedFileEntity> files = uploadedFileRepository.findAllByChatId(chatId);
        List<UploadedFileEntity> notices = files.stream()
                .filter(UploadedFileEntity::isNoticeOfBidding)
                .toList();

        files.stream()
                .filter(UploadedFileEntity::isTermsWithoutBidding)
                .forEach(terms -> linkToNotice(terms, notices));

        return files.stream()
                .filter(UploadedFileEntity::isTermsWithoutBidding)
                .toList();
    }

    @Transactional
    public List<BiddingFiles> biddingsInChat(UUID chatId) {
        List<UploadedFileEntity> documents = uploadedFileRepository.findAllByChatId(chatId)
                .stream()
                .filter(file -> !file.isCostSheet())
                .toList();
        List<UploadedFileEntity> files = currentVersions(documents);

        files.forEach(fileChunkIndex::addIfMissing);

        Map<String, List<UploadedFileEntity>> filesByBidding = files.stream()
                .sorted(Comparator.comparing(UploadedFileEntity::getUploadedAt))
                .collect(Collectors.groupingBy(UploadedFileEntity::biddingGroup, LinkedHashMap::new, Collectors.toList()));

        return filesByBidding.values()
                .stream()
                .map(BiddingFiles::of)
                .toList();
    }

    private List<UploadedFileEntity> currentVersions(List<UploadedFileEntity> files) {
        Map<String, UploadedFileEntity> newestByGroup = files.stream()
                .collect(Collectors.toMap(
                        UploadedFileEntity::versionGroup,
                        Function.identity(),
                        (file, other) -> file.isNewerThan(other) ? file : other,
                        LinkedHashMap::new
                ));

        return List.copyOf(newestByGroup.values());
    }

    private void linkToNotice(UploadedFileEntity terms, List<UploadedFileEntity> notices) {
        if (notices.isEmpty()) {
            return;
        }

        termsMatcher.noticeOf(terms, notices)
                .ifPresent(notice -> terms.setBidding(notice.getBidding()));
    }

    public List<UploadedFileEntity> findAllById(Set<UUID> ids) {
        List<UploadedFileEntity> uploadedFiles = uploadedFileRepository.findAllById(ids);

        if (uploadedFiles.size() < ids.size()) {
            throw new EntityNotFoundException("Arquivo não encontrado");
        }

        return uploadedFiles;
    }

    @Transactional(readOnly = true)
    public String excerptOf(Set<UUID> ids) {
        List<UploadedFileEntity> uploadedFiles = findAllById(ids);
        int charactersPerFile = fileExcerpt.maxCharacters() / uploadedFiles.size();

        return uploadedFiles.stream()
                .map(uploadedFile -> beginningOf(uploadedFile, charactersPerFile))
                .collect(Collectors.joining("\n\n"));
    }

    private String beginningOf(UploadedFileEntity uploadedFile, int characters) {
        String text = textOf(uploadedFile);

        return "Arquivo: " + uploadedFile.getName() + "\n" + text.substring(0, Math.min(text.length(), characters));
    }

    private String textOf(UploadedFileEntity uploadedFile) {
        if (uploadedFile.isCostSheet()) {
            return costSheetService.describe(uploadedFile);
        }

        return String.join("\n", contentsOf(uploadedFile));
    }

    private List<String> contentsOf(UploadedFileEntity uploadedFile) {
        return uploadedFile.getPages()
                .stream()
                .map(UploadedFilePageEntity::getContent)
                .toList();
    }

    private UploadedFileEntity read(String name, String contentHash, byte[] content) {
        if (costSheetReader.canRead(content)) {
            return readCostSheet(name, contentHash, content);
        }

        return readPdf(name, contentHash, content);
    }

    private UploadedFileEntity readCostSheet(String name, String contentHash, byte[] content) {
        CostSheetFile file = costSheetReader.read(content);
        rejectSuspiciousCostSheet(name, file);

        UploadedFileEntity uploadedFile = uploadedFileMapper.toEntity(name, contentHash);
        uploadedFile.setType(UploadedFileType.COST_SHEET);
        biddingService.register(file.bidding(), false)
                .ifPresent(uploadedFile::setBidding);

        costSheetService.save(file.costSheet(), uploadedFileRepository.save(uploadedFile));

        return uploadedFile;
    }

    private UploadedFileEntity readPdf(String name, String contentHash, byte[] content) {
        PdfDocument document = pdfReader.read(content);
        UploadedFileEntity uploadedFile = uploadedFileMapper.toEntity(name, contentHash);
        List<String> texts = document.pages()
                .stream()
                .map(PdfPage::content)
                .toList();

        document.pages()
                .stream()
                .map(page -> uploadedFileMapper.toPageEntity(uploadedFile, page))
                .forEach(uploadedFile.getPages()::add);

        uploadedFile.setPdfCreatedAt(document.createdAt());
        uploadedFile.setPublishedOn(signatureDate.latestIn(texts).orElse(null));

        return uploadedFile;
    }

    private CompletableFuture<Optional<IdentifiedFile>> identify(UploadedFileEntity uploadedFile) {
        if (uploadedFile.getType() != null) {
            return CompletableFuture.completedFuture(Optional.empty());
        }

        List<String> pages = contentsOf(uploadedFile);

        return Mono.fromCallable(() -> fileIdentifier.identify(pages))
                .subscribeOn(Schedulers.boundedElastic())
                .toFuture();
    }

    private void classify(UploadedFileEntity uploadedFile, IdentifiedFile identified) {
        uploadedFile.setType(identified.type());
        uploadedFile.setTermsStartPage(identified.termsStartPage());

        biddingService.register(identified.bidding(), identified.type().hasNotice())
                .ifPresent(uploadedFile::setBidding);
    }

}
