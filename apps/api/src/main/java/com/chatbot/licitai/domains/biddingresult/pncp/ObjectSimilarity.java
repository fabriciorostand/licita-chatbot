package com.chatbot.licitai.domains.biddingresult.pncp;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class ObjectSimilarity {

    private final Map<String, Double> rarityByRoot;

    public ObjectSimilarity(String object, List<PncpPurchase> purchases) {
        List<ObjectWords> published = purchases.stream()
                .map(purchase -> ObjectWords.of(purchase.object()))
                .toList();

        rarityByRoot = ObjectWords.of(object).roots().stream()
                .collect(Collectors.toMap(Function.identity(), root -> rarityOf(root, published)));
    }

    public double of(PncpPurchase purchase) {
        ObjectWords words = ObjectWords.of(purchase.object());

        return rarityOf(root -> words.roots().contains(root)) / rarityOf(root -> true);
    }

    private double rarityOf(Predicate<String> condition) {
        return rarityByRoot.entrySet().stream()
                .filter(rarity -> condition.test(rarity.getKey()))
                .mapToDouble(Map.Entry::getValue)
                .sum();
    }

    private double rarityOf(String root, List<ObjectWords> published) {
        long appearances = published.stream()
                .filter(words -> words.roots().contains(root))
                .count();

        return Math.log1p(published.size() / (1.0 + appearances));
    }

}
