package com.chatbot.licitai.domains.biddingresult.pncp;

import com.chatbot.licitai.domains.bidding.BiddingEntity;
import com.chatbot.licitai.domains.bidding.NumberParts;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
public class PncpPurchaseMatcher {

    private static final double SIMILAR = 0.5;

    public List<PncpPurchase> matching(BiddingEntity bidding, List<PncpPurchase> purchases) {
        List<PncpPurchase> sameProcess = purchases.stream()
                .filter(purchase -> hasProcess(purchase, bidding.getProcessNumber()))
                .toList();
        List<PncpPurchase> sameNumber = (sameProcess.isEmpty() ? purchases : sameProcess).stream()
                .filter(purchase -> hasNumber(purchase, bidding))
                .toList();
        List<PncpPurchase> matching = sameNumber.isEmpty() ? sameProcess : sameNumber;

        if (isSameBidding(matching)) {
            return matching;
        }

        List<PncpPurchase> sameObject = withObjectOf(bidding, matching);

        return isSameBidding(sameObject) ? sameObject : List.of();
    }

    public List<PncpPurchase> matching(AskedPurchase asked, List<PncpPurchase> purchases) {
        if (asked.hasOnlyObject()) {
            return similar(asked, purchases);
        }

        List<PncpPurchase> sameNumber = purchasesWhere(purchases, purchase -> hasNumber(purchase, asked.number()));
        List<PncpPurchase> sameProcess = purchasesWhere(purchases, purchase -> hasProcess(purchase, asked.process()));
        List<PncpPurchase> sameBoth = purchasesWhere(sameNumber, sameProcess::contains);

        if (!sameBoth.isEmpty()) {
            return sameBoth;
        }

        return Stream.concat(sameNumber.stream(), sameProcess.stream())
                .toList();
    }

    public List<PncpPurchase> similar(AskedPurchase asked, List<PncpPurchase> purchases) {
        if (asked.object() == null) {
            return List.of();
        }

        ObjectSimilarity similarity = new ObjectSimilarity(asked.object(), purchases);

        return purchases.stream()
                .filter(purchase -> similarity.of(purchase) >= SIMILAR)
                .sorted(Comparator.comparingDouble(similarity::of).reversed())
                .toList();
    }

    public List<PncpPurchase> distinctIn(int year, List<PncpPurchase> purchases) {
        Map<List<NumberParts>, PncpPurchase> purchaseByNumberAndProcess = purchases.stream()
                .filter(purchase -> purchase.year() == year)
                .collect(Collectors.toMap(
                        purchase -> List.of(numberOf(purchase.number()), NumberParts.of(purchase.process())),
                        Function.identity(),
                        (first, second) -> first.hasResult() ? first : second,
                        LinkedHashMap::new));

        return List.copyOf(purchaseByNumberAndProcess.values());
    }

    private List<PncpPurchase> withObjectOf(BiddingEntity bidding, List<PncpPurchase> purchases) {
        if (bidding.getObject() == null) {
            return List.of();
        }

        ObjectWords object = ObjectWords.of(bidding.getObject());
        ToDoubleFunction<PncpPurchase> similarity = purchase -> ObjectWords.of(purchase.object()).shareIn(object);
        double closest = purchases.stream()
                .mapToDouble(similarity)
                .filter(share -> share >= SIMILAR)
                .max()
                .orElse(1);
        List<PncpPurchase> sameObject = purchasesWhere(purchases, purchase -> similarity.applyAsDouble(purchase) == closest);
        List<PncpPurchase> valid = purchasesWhere(sameObject, purchase -> !purchase.isCancelled());

        return valid.isEmpty() ? sameObject : valid;
    }

    private List<PncpPurchase> purchasesWhere(List<PncpPurchase> purchases, Predicate<PncpPurchase> condition) {
        return purchases.stream()
                .filter(condition)
                .toList();
    }

    private boolean isSameBidding(List<PncpPurchase> purchases) {
        return purchases.stream()
                .map(purchase -> List.of(NumberParts.of(purchase.number()), NumberParts.of(purchase.process())))
                .distinct()
                .count() == 1;
    }

    private NumberParts numberOf(String number) {
        String withoutYear = number.replaceFirst("/\\d{4}$", "");
        String withoutPortalPrefix = withoutYear.replaceFirst("^9(?=\\d{4}$)", "");

        return NumberParts.of(withoutPortalPrefix);
    }

    public boolean hasProcess(PncpPurchase purchase, String process) {
        return NumberParts.of(process).startsLike(NumberParts.of(purchase.process()));
    }

    private boolean hasNumber(PncpPurchase purchase, String number) {
        return number != null && numberOf(purchase.number()).equals(numberOf(number));
    }

    private boolean hasNumber(PncpPurchase purchase, BiddingEntity bidding) {
        return bidding.getNumber() != null
                && Objects.equals(bidding.getYear(), purchase.year())
                && NumberParts.of(bidding.getNumber()).equals(NumberParts.of(purchase.number()));
    }

}
