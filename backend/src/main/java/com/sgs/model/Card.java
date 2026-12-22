package com.sgs.model;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class Card {
    private int id;
    private Suit suit;
    /** 乐·蔡文姬【霜笳】：这张牌带「胡笳」标记（标记跟着牌走） */
    private boolean hujia;
    private int point;        // 1-13
    private CardType type;
    /** 转化技用：临时改变的展示/结算类型，如方块牌当乐不思蜀；进弃牌堆时清空 */
    private CardType asType;
    /** 武·陆逊【雄幕】：这张牌不计入持有者的手牌上限；离开手牌时清空 */
    private boolean noHandLimit;
    /** 内部标记：这张牌是本次「使用」的牌（用于【天任】区分「因使用」与「因弃置」） */
    private boolean usedByPlay;
    /** 虚拟牌（如【平襄】视为使用的火【杀】）：不进入弃牌堆 */
    private boolean virtual;
    /** 族钟琰【观骨】：这张牌经【观骨】获得；打出【杀】时无次数限制且不计入本回合出杀次数；进弃牌堆时清空 */
    private boolean guanguObtained;

    public Card(int id, Suit suit, int point, CardType type) {
        this.id = id;
        this.suit = suit;
        this.point = point;
        this.type = type;
    }

    /** 实际生效的类型，判定区、展示都用这个 */
    public CardType getShowType() {
        return asType == null ? type : asType;
    }

    public boolean isRed() { return suit.isRed(); }

    public String getPointLabel() {
        switch (point) {
            case 1: return "A";
            case 11: return "J";
            case 12: return "Q";
            case 13: return "K";
            default: return String.valueOf(point);
        }
    }

    /** 形如 红桃K */
    public String getLabel() {
        return suit.getCn() + getPointLabel();
    }

    public String getDisplayName() {
        return getShowType().getCn();
    }
}