package com.sgs.engine;

import com.sgs.model.Card;
import com.sgs.model.CardType;
import com.sgs.model.Suit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 标准身份局牌堆（145 张）。
 *
 * 牌面参考原版三国杀的牌型与颜色约束重新编排：【桃】和【桃园结义】只出现在红色花色，
 * 火【杀】为红色、雷【杀】为黑色。整副牌中的黑桃 2-9 由旧实现的 27 张压缩到 13 张，
 * 降低闪电连续命中的频率，同时保留普通牌、锦囊和装备的花色平衡。
 *
 * 花色字母：S=黑桃、H=红桃、C=梅花、D=方块；点数 A/J/Q/K 分别表示 1/11/12/13。
 */
public final class CardLibrary {

    private CardLibrary() {}

    private static final Map<CardType, List<String>> SPECS = new LinkedHashMap<>();

    static {
        add(CardType.SHA,
                "S7", "S8", "S9", "S10", "SJ", "SQ", "SK",
                "H2", "H6", "H7", "H8", "H8", "H9", "HJ", "HK",
                "C2", "C3", "C4", "C5", "C6", "C7", "C8", "CJ",
                "D6", "D7", "D8", "D9", "DJ", "DJ", "DQ");
        add(CardType.HUOSHA,
                "H4", "H7", "H10", "D4", "D5");
        add(CardType.LEISHA,
                "S10", "SJ", "SK",
                "C4", "C5", "C6", "C7", "C8", "C9");
        add(CardType.SHAN,
                "H2", "H3", "H6", "H7", "H8", "H9", "HJ",
                "D2", "D3", "D4", "D8", "D9", "DJ", "DQ", "DK");
        add(CardType.TAO,
                "H2", "H3", "H4", "H6", "H7", "H8", "H9", "DQ");
        add(CardType.JIU,
                "S3", "S9", "C3", "C9", "D9");

        add(CardType.GUOHE,
                "S3", "S4", "S10", "H9", "C10", "DJ");
        add(CardType.SHUNSHOU,
                "S3", "C3", "C4", "D3", "D4");
        add(CardType.WUZHONG,
                "H7", "H8", "HJ", "DA");
        add(CardType.JUEDOU,
                "SA", "SK", "C2");
        add(CardType.NANMAN,
                "S7", "C7", "CK");
        add(CardType.LEIBU,
                "S6", "C6", "HK");
        add(CardType.WUGU,
                "H3", "H4");
        add(CardType.HUOGONG,
                "H2", "H3", "DQ");
        add(CardType.TIEXUO,
                "C10", "CJ", "CQ", "CK", "SJ", "SQ");
        add(CardType.SHANDIAN,
                "SA", "SK");
        add(CardType.BINGLIANG,
                "S10", "C4");
        add(CardType.WANJIAN,
                "D10");
        add(CardType.TAOYUAN,
                "HA");
        add(CardType.WUXIE,
                "HA", "CJ", "CK", "DJ");

        add(CardType.ZHUGENU, "HA", "DA");
        add(CardType.QINGGANG, "S6");
        add(CardType.CIXIONG, "SQ");
        add(CardType.QINGLONG, "SK");
        add(CardType.ZHANGBA, "SA");
        add(CardType.GUANSHI, "D5");
        add(CardType.FANGTIAN, "DQ");
        add(CardType.QILIN, "H5");
        add(CardType.GUDINGDAO, "SA");
        add(CardType.ZHUQUE, "DA");

        add(CardType.BAGUA, "S2", "CJ");
        add(CardType.RENWANG, "C2");
        add(CardType.TENGJIA, "CA");
        add(CardType.BAIYINSHIZI, "C2");

        add(CardType.CHITU, "H5");
        add(CardType.DAYUAN, "SK");
        add(CardType.ZIXING, "DK");
        add(CardType.DELU, "SJ");
        add(CardType.JUEYING, "HA");
        add(CardType.ZHUAHUANG, "HK");

        add(CardType.DASHANDIAN, "S9");
        add(CardType.MUNIU, "D5", "SJ", "CJ");
        add(CardType.JIEDA, "CQ", "CK");
    }

    private static void add(CardType type, String... cards) {
        SPECS.put(type, List.of(cards));
    }

    /** 构建一副新牌（未洗） */
    public static List<Card> buildDeck() {
        List<Card> deck = new ArrayList<>(totalCards());
        int id = 1;
        for (Map.Entry<CardType, List<String>> entry : SPECS.entrySet()) {
            CardType type = entry.getKey();
            for (String spec : entry.getValue()) {
                char suitChar = spec.charAt(0);
                int point = parsePoint(spec.substring(1));
                deck.add(new Card(id++, parseSuit(suitChar), point, type));
            }
        }
        return deck;
    }

    public static void shuffle(List<Card> deck) {
        Collections.shuffle(deck);
    }

    public static int totalCards() {
        return SPECS.values().stream().mapToInt(List::size).sum();
    }

    private static Suit parseSuit(char c) {
        return switch (c) {
            case 'S' -> Suit.SPADE;
            case 'H' -> Suit.HEART;
            case 'C' -> Suit.CLUB;
            case 'D' -> Suit.DIAMOND;
            default -> throw new IllegalArgumentException("未知花色字母：" + c);
        };
    }

    private static int parsePoint(String p) {
        return switch (p) {
            case "A" -> 1;
            case "J" -> 11;
            case "Q" -> 12;
            case "K" -> 13;
            default -> Integer.parseInt(p);
        };
    }
}
