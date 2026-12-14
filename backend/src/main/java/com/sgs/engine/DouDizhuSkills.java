package com.sgs.engine;

import com.sgs.model.Card;
import com.sgs.model.Game;
import com.sgs.model.Pending;
import com.sgs.model.Player;
import com.sgs.model.Role;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.sgs.engine.EngineUtils.*;

/** 斗地主地主专属技能：【飞扬】【跋扈】。 */
final class DouDizhuSkills {

    private DouDizhuSkills() {}

    /**
     * 判定阶段开始时询问【飞扬】。返回 true 表示已经挂起询问，调用方必须立即 return。
     * 每回合只询问一次；手牌不足两张时不能发动。
     */
    static boolean startFeiyang(Game g, Player p) {
        if (g == null || p == null || !g.isDouDizhu()) return false;
        if (p.getRole() != Role.LANDLORD || p.isFeiyangAsked()) return false;
        if (p.getJudges().isEmpty()) return false;

        p.setFeiyangAsked(true);
        if (p.getHand().size() < 2) {
            g.log("【飞扬】" + p.getName() + " 手牌不足两张，无法发动");
            return false;
        }

        Pending pd = new Pending();
        pd.setType(Pending.Type.FEIYANG);
        pd.setSeat(p.getSeat());
        pd.setNeed(2);
        pd.setMinNeed(2);
        pd.setMaxNeed(2);
        pd.setOptions(p.getHand().stream().map(Card::getId).collect(Collectors.toList()));
        pd.setPrompt("【飞扬】：判定区有 " + p.getJudges().size()
                + " 张牌，可弃置两张手牌并弃置判定区所有牌");
        g.setPending(pd);
        g.log("【飞扬】询问【" + p.getName() + "】是否弃两张手牌清空判定区");
        g.touch();
        return true;
    }

    /** 【飞扬】答复：cardIds 为空表示放弃；否则必须恰好两张手牌。 */
    static void feiyang(Game g, int seat, List<Integer> cardIds) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.FEIYANG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【飞扬】的结算");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        if (cardIds == null || cardIds.isEmpty()) {
            g.setPending(null);
            g.log("【飞扬】" + p.getName() + " 放弃发动");
            DrawPhaseEngine.judgePhase(g);
            g.touch();
            return;
        }
        if (cardIds.size() != 2) {
            throw new IllegalArgumentException("【飞扬】需要恰好弃置两张手牌");
        }
        if (cardIds.get(0).equals(cardIds.get(1))) {
            throw new IllegalArgumentException("不能重复选择同一张牌");
        }

        List<Card> picked = new ArrayList<>();
        for (Integer id : cardIds) {
            Card c = p.getHand().stream().filter(x -> x.getId() == id).findFirst().orElse(null);
            if (c == null) throw new IllegalArgumentException("手牌中没有这张牌");
            picked.add(c);
        }
        for (Card c : picked) {
            p.getHand().remove(c);
            toDiscard(g, c);
        }

        List<Card> judges = new ArrayList<>(p.getJudges());
        p.getJudges().clear();
        for (Card c : judges) toDiscard(g, c);

        g.setPending(null);
        g.log("【飞扬】" + p.getName() + " 弃置两张手牌，弃置判定区 "
                + judges.size() + " 张牌");
        if (!g.isPlaying() || !p.isAlive()) return;

        // 判定区已清空，直接进入摸牌阶段（双雄 / 突袭等摸牌阶段技能仍会正常触发）
        JudgeEngine.afterJudgePhase(g, p);
        g.touch();
    }
}
