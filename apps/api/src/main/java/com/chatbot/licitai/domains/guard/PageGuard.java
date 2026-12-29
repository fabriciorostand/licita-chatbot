package com.chatbot.licitai.domains.guard;

import com.chatbot.licitai.domains.uploadedfile.chunk.PageSplitter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
public class PageGuard {

    private static final int PASSAGE_LENGTH = 1000;
    private static final int SIMULTANEOUS_PASSAGES = 6;

    private static final Pattern REPEATED_FILLER = Pattern.compile("([ _.-])\\1+");

    private final InputGuard inputGuard;
    private final PageSplitter pageSplitter;

    public CompletableFuture<Optional<Integer>> findSuspiciousPage(List<String> pages) {
        List<Passage> passages = IntStream.range(0, pages.size())
                .boxed()
                .flatMap(index -> passagesOf(index + 1, pages.get(index)))
                .toList();

        return Flux.fromIterable(passages)
                .flatMapSequential(passage -> Mono.fromCallable(() -> inputGuard.blocksInFile(passage.content()))
                        .subscribeOn(Schedulers.boundedElastic())
                        .filter(blocked -> blocked)
                        .map(blocked -> passage.pageNumber()), SIMULTANEOUS_PASSAGES)
                .next()
                .singleOptional()
                .toFuture();
    }

    private Stream<Passage> passagesOf(int pageNumber, String page) {
        String text = REPEATED_FILLER.matcher(page)
                .replaceAll("$1");

        return pageSplitter.split(text, PASSAGE_LENGTH)
                .stream()
                .map(content -> new Passage(pageNumber, content));
    }

    private record Passage(int pageNumber, String content) {
    }

}
