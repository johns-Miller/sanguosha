<template>
  <div class="game" v-if="state" :class="{ narrow: isNarrow, 'overlay-collapsed': overlayCollapsed }">
    <!-- 弹窗收起后，只留一个「展开弹窗」浮动按钮；收起按钮在各自弹窗的右上角 -->
    <button
      v-if="pendingYours && overlayCollapsed"
      class="overlay-toggle"
      title="展开操作弹窗"
      @click="overlayCollapsed = false"
    >展开弹窗</button>
    <!-- 轮到自己响应：白底黑框提示框 + 灰暗遮罩，点「知道了」收起 -->
    <div v-if="showPendDialog" class="pend-mask" @click.self="ackPend">
      <div class="pend-dialog">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="pd-title">轮到你响应</div>
        <div class="pd-body">{{ pending.prompt || '请按提示完成操作' }}</div>
        <div class="pd-actions">
          <el-button type="primary" @click="ackPend">知道了</el-button>
        </div>
      </div>
    </div>

    <!-- 投降投票：队友全部同意才生效；非阻塞浮动条，不影响正常出牌 -->
    <div
      v-if="state.surrender || state.surrenderPending"
      class="surrender-bar"
      :class="{ mine: state.surrender ? state.surrender.mine : true }"
    >
      <div v-if="!state.surrender" class="sb-title">
        🏳️ 投降已全票通过，等待当前结算结束后该阵营全员阵亡
      </div>
      <template v-else>
      <div class="sb-title">
        🏳️ {{ state.surrender.proposerName }} 发起投降（{{ state.surrender.factionCn }}）
        <span class="sb-progress">{{ state.surrender.agreeSeats.length }}/{{ state.surrender.total }}</span>
      </div>
      <div class="sb-seats">
        <span class="sb-tag ok">同意 {{ seatListText(state.surrender.agreeSeats) }}</span>
        <span v-if="state.surrender.refuseSeats.length" class="sb-tag no">
          反对 {{ seatListText(state.surrender.refuseSeats) }}
        </span>
        <span v-if="state.surrender.waitSeats.length" class="sb-tag wait">
          待表决 {{ seatListText(state.surrender.waitSeats) }}
        </span>
      </div>
      <div v-if="state.surrender.canVote" class="sb-actions">
        <el-button type="danger" size="small" @click="doSurrenderVote(true)">同意投降</el-button>
        <el-button size="small" @click="doSurrenderVote(false)">反对</el-button>
      </div>
      <template v-else>
        <div v-if="isSurrenderProposer" class="sb-actions">
          <el-button link size="small" @click="doSurrenderWithdraw">撤回投票</el-button>
        </div>
        <div v-else-if="state.surrender.mine" class="sb-note">已表态，等待其余队友表决</div>
      </template>
      </template>
    </div>

    <!-- 顶栏 -->
    <header class="topbar">
      <div class="tb-left">
        <button
          v-if="isNarrow && state.status !== 'WAITING'"
          class="drawer-btn" title="历史轮" @click="toggleDrawer('history')"
        >轮</button>
        <span class="room-id">房间 {{ state.roomId }}</span>
        <span v-if="state.dragonTiger" class="chip mode-chip">龙虎斗 2v2</span>
        <span v-if="state.douDizhu" class="chip mode-chip">斗地主</span>
        <span v-if="state.douDizhu && state.dizhuSeat >= 0" class="chip">
          地主 {{ seatName(state.dizhuSeat) }} · 底分 {{ state.baseScore }}
        </span>
        <span v-if="isWatcher" class="chip watch-chip">观战</span>
        <span v-if="state.status !== 'CHOOSING'" class="chip">第 {{ state.round }} 轮</span>
        <span v-if="state.status !== 'CHOOSING'" class="chip phase">{{ state.phaseCn }}</span>
      </div>
      <div class="tb-center">
        <span v-if="state.myRoleCn" class="my-role" :class="'r-' + state.myRole">
          你的身份：{{ state.myRoleCn }}
        </span>
        <span class="chip">牌堆 {{ state.deckCount }}</span>
        <span class="chip">弃牌 {{ state.discardCount }}</span>
      </div>
      <div class="tb-right">
        <button
          v-if="isNarrow && state.status !== 'WAITING'"
          class="drawer-btn" title="玩家聊天" @click="toggleDrawer('chat')"
        >聊</button>
        <el-button v-if="isWatcher" size="small" plain @click="backToLobby">退出观战</el-button>
        <template v-else>
          <el-button
            v-if="amHost && state.status !== 'WAITING'"
            size="small" plain type="danger" @click="doDissolve"
          >解散房间</el-button>
          <el-button v-if="state.status === 'WAITING' && !amHost" size="small" plain @click="quit">
            离开
          </el-button>
          <el-button
            v-if="notifySupported && !desktopNotifyOn && (state.status === 'CHOOSING' || state.status === 'PLAYING')"
            size="small" plain @click="enableDesktopNotify"
          >开启桌面提醒</el-button>
          <el-button
            v-if="state.status === 'PLAYING' && state.canSurrender"
            size="small" plain type="danger" @click="doSurrender"
          >发起投降</el-button>
          <el-button
            v-else-if="state.status === 'PLAYING' && (state.surrender || state.surrenderPending)"
            size="small" plain disabled
          >{{ state.surrender ? '投降表决中' : '投降结算中' }}</el-button>
          <span v-else-if="state.status === 'PLAYING' && state.surrenderCooldown > 0" class="chip">
            投降冷却 {{ state.surrenderCooldown }} 轮
          </span>
          <el-button
            v-if="state.status === 'CHOOSING' || state.status === 'PLAYING'"
            size="small" plain type="warning" @click="doQuit"
          >退出对局</el-button>
          <el-button v-if="state.status === 'FINISHED'" size="small" plain @click="backToLobby">
            返回大厅
          </el-button>
        </template>
      </div>
    </header>

    <!-- ① 顶部：各玩家信息（按座位排列，主公身份随机故不固定位置） -->
    <section class="players-bar" ref="barRef" v-if="state.status !== 'WAITING'">
      <PlayerTopCard
        v-for="p in state.players"
        :key="p.seat"
        :data-seat="p.seat"
        :player="p"
        :selectable="seatSelectable(p)"
        :selected="selectedTargets.includes(p.seat) || skillTargets.includes(p.seat) || endSkillTargets.includes(p.seat)"
        :can-interact="canInteractWith(p)"
        :range-free="selectedCard?.type === 'JUEDOU' || (skillMode && mySkill === 'LIJIAN')"
        @select="onSeatSelect"
        @gift="onGift"
        @skill-detail="(sk) => showDetail(sk.cn, sk.desc)"
        @general-detail="(d) => showDetail('武将详情' + (d.general ? ' · ' + d.general : ''), d.text)"
      />
      <!-- 攻击指向箭头：谁打向谁，所有玩家可见 -->
      <svg
        v-if="arrowShapes.length"
        class="arrow-layer"
        :viewBox="`0 0 ${barSize.w} ${barSize.h}`"
        preserveAspectRatio="none"
      >
        <g v-for="a in arrowShapes" :key="a.key" class="arrow-g">
          <path class="arrow-line-bg" :d="a.line" />
          <path class="arrow-line" :d="a.line" />
          <polygon class="arrow-head" :points="a.head" />
          <text v-if="a.label" class="arrow-label" :x="a.lx" :y="a.ly">{{ a.label }}</text>
        </g>
      </svg>
    </section>

    <!-- 窄屏抽屉遮罩 -->
    <div v-if="isNarrow && drawer" class="drawer-mask" @click="drawer = ''"></div>

    <div class="body">
      <!-- ② 左上：历史轮（默认折叠，点击展开） -->
      <aside class="history" v-if="state.status !== 'WAITING'" :class="{ open: drawer === 'history' }">
        <div class="pane-head">
          <span>历史轮</span>
          <button v-if="isNarrow" class="pane-close" title="收起" @click="drawer = ''">×</button>
        </div>
        <div class="hist-list">
          <div
            v-for="g in historyRounds"
            :key="g.round"
            class="hist-item"
            :class="{ open: !!expandedRounds[g.round] }"
          >
            <button type="button" class="hist-title" @click="toggleRound(g.round)">
              <span class="hist-arrow">{{ expandedRounds[g.round] ? '▾' : '▸' }}</span>
              <span class="hist-name">{{ roundLabel(g.round) }}</span>
              <span class="hist-count">{{ g.lines.length }} 条</span>
            </button>
            <div v-if="expandedRounds[g.round]" class="hist-body">
              <p v-for="(l, i) in g.lines" :key="i" class="hist-line">
                <span class="hist-time">{{ l.time }}</span>{{ l.text }}
              </p>
            </div>
          </div>
          <div v-if="!historyRounds.length" class="hist-empty">还没有结束的轮次</div>
        </div>
      </aside>

      <!-- ③ 中间：本轮行动区 -->
      <main class="stage">
        <!-- 等待开局 -->
        <section v-if="state.status === 'WAITING'" class="waiting">
          <h2>房间 {{ state.roomId }}</h2>
          <p class="wait-sub">
            等待玩家加入（{{ state.playerCount }} / {{ state.dragonTiger ? 4 : 5 }}）
            <template v-if="state.dragonTiger"> · 龙虎斗固定 4 人</template>
          </p>
          <p v-if="state.freeMode" class="free-mode-bar">
            <span class="free-badge">自由模式</span>
            全部 {{ allGeneralCount }} 名武将任选，可用来逐个试技能
          </p>
          <div class="wait-players">
            <div v-for="p in state.players" :key="p.seat" class="wait-player">
              <span class="num">{{ p.seat + 1 }}</span>
              <span class="wname">{{ p.name }}</span>
              <span v-if="p.robot" class="bot-tag">电脑</span>
              <span v-if="p.seat === state.hostSeat" class="host-tag">房主</span>
            </div>
          </div>
          <div v-if="isHost" class="wait-actions">
            <el-button type="primary" size="large" @click="doStart">开 始 游 戏</el-button>
            <el-button
              type="success"
              size="large"
              plain
              :loading="addingBot"
              :disabled="state.playerCount >= (state.dragonTiger ? 4 : 5)"
              @click="doAddBot"
            >添 加 电 脑</el-button>
            <el-button size="large" plain type="danger" @click="doDissolve">解 散 房 间</el-button>
          </div>
          <div v-if="isHost" class="free-switch">
            <el-switch v-model="freeModeOn" active-text="自由模式（全部武将任选）" />
            <span class="free-switch-tip">开启后选将阶段可以挑任意武将（含神将 / 乐·蔡文姬），适合测试技能</span>
          </div>
          <div v-if="isHost" class="free-switch pool-switch">
            <span class="pool-label">武将池</span>
            <el-select v-model="generalPoolOn" size="default" class="pool-select">
              <el-option value="CLASSIC" label="经典（神 / 乐 / 界 / 妖按概率出现）" />
              <el-option value="STANDARD" label="标准（只出普通概率武将）" />
              <el-option value="GODS" label="诸神之战（只出神 / 乐 / 界 / 妖）" />
            </el-select>
            <span class="free-switch-tip">{{ poolChooseTip }}</span>
          </div>
          <p v-if="state.dragonTiger" class="hint">龙虎斗 2v2：1/4 号位为【龙】、2/3 号位为【虎】，4 人即可开局</p>
          <p v-else class="hint">2 人即可开始；5 人体验完整身份局（主忠反反内）</p>
          <p v-if="isHost && !state.dragonTiger" class="hint">人不够可以点「添加电脑」补位，真人 + 电脑最多 5 人</p>
          <p v-if="isHost" class="hint">解散后房间立即删除，其他玩家会退回大厅</p>
          <p v-if="isWatcher" class="hint">你正在观战，房主开始后进入选将</p>
        </section>

        <!-- 选将 -->
        <section v-else-if="state.status === 'CHOOSING'" class="choosing">
          <template v-if="isWatcher">
            <h2>选将中</h2>
            <div v-if="lordPlayer" class="lord-pick-banner" :class="{ revealed: lordPlayer.generalPicked }">
              <span class="lord-pick-tag">主公</span>
              <span v-if="lordPlayer.generalPicked">
                主公【{{ lordPlayer.name }}】已选择 <b>{{ lordPlayer.general }}</b>
                <span v-if="lordPlayer.kingdom" class="cand-kingdom" :class="'k-' + kClass(lordPlayer.kingdom)">{{ lordPlayer.kingdom }}</span>
                <span v-if="lordPlayer.skills?.length" class="lord-pick-skills">
                  {{ lordPlayer.skills.map((sk) => sk.cn).join(' / ') }}
                </span>
              </span>
              <span v-else>等待主公【{{ lordPlayer.name }}】选择武将…</span>
            </div>
            <p class="wait-sub">
              {{ state.freeMode ? '自由模式：玩家可以从全部武将中任选' : `玩家正在从三个随机武将中三选一（${state.generalPoolCn || '经典'}池，每人还能整组重随一次）` }}；身份局由主公先选并公开，随后其他人开始选，全部选完后自动开局
            </p>
            <div class="choosing-others">
              <span
                v-for="p in state.players"
                :key="p.seat"
                class="other-chip"
                :class="{ done: p.generalPicked }"
              >{{ p.name }} · {{ p.quit ? '已退出' : (p.generalPicked ? '已选择' : '选择中') }}</span>
            </div>
          </template>
          <template v-else>
            <div v-if="lordPlayer" class="lord-pick-banner" :class="{ revealed: lordPlayer.generalPicked }">
              <span class="lord-pick-tag">主公</span>
              <span v-if="lordPlayer.generalPicked">
                主公【{{ lordPlayer.name === me?.name ? '你' : lordPlayer.name }}】已选择 <b>{{ lordPlayer.general }}</b>
                <span v-if="lordPlayer.kingdom" class="cand-kingdom" :class="'k-' + kClass(lordPlayer.kingdom)">{{ lordPlayer.kingdom }}</span>
                <span v-if="lordPlayer.skills?.length" class="lord-pick-skills">
                  {{ lordPlayer.skills.map((sk) => sk.cn).join(' / ') }}
                </span>
              </span>
              <span v-else>等待主公【{{ lordPlayer.name }}】选择武将…</span>
            </div>
            <template v-if="waitingForLord">
              <h2>等待主公选择武将</h2>
              <p class="wait-sub">
                主公【{{ lordPlayer.name }}】正在选择；主公选定并公开后，其他玩家再开始选将。
              </p>
              <div class="choosing-others">
                <span
                  v-for="p in state.players"
                  :key="'wl-' + p.seat"
                  class="other-chip"
                  :class="{ done: p.generalPicked }"
                >{{ p.name }} · {{ p.quit ? '已退出' : (p.generalPicked ? '已选择' : '等待主公') }}</span>
              </div>
            </template>
            <template v-else>
            <h2>选择你的武将</h2>
            <p v-if="state.freeMode" class="wait-sub">
              自由模式：全部 {{ allGeneralCount }} 名武将（含神将、乐·蔡文姬）任选，可与别人选同一个；选完还能改选
            </p>
            <p v-else class="wait-sub">{{ poolChooseTip }}</p>
            <el-input
              v-if="state.freeMode"
              v-model="candKeyword"
              class="cand-search"
              placeholder="搜索武将名，如 华佗 / 郭嘉 / 蔡文姬"
              clearable
            />
            <div class="cand-scroll">
            <template v-for="(grp, gi) in candidateGroups" :key="'grp-' + gi">
              <div v-if="grp.title" class="cand-group">{{ grp.title }}</div>
              <div class="cand-list" :class="{ free: state.freeMode, old: gi > 0 }">
              <div
                v-for="c in grp.list"
                :key="c.general"
                class="cand"
                :class="{ active: pickedGeneral === c.general, locked: mePicked && pickedGeneral !== c.general }"
                @click="selectCandidate(c.general)"
              >
                <div class="cand-head">
                  <span class="cand-name">{{ c.general }}</span>
                  <span v-if="c.kingdom" class="cand-kingdom" :class="'k-' + kClass(c.kingdom)">{{ c.kingdom }}</span>
                  <span class="cand-gender">{{ c.genderCn }}</span>
                  <span v-if="c.hp" class="cand-hp">体力 {{ c.hp }}</span>
                </div>
                <div class="cand-skills">
                  <div v-for="sk in candSkills(c)" :key="sk.name" class="cand-skill-row">
                    <div class="cand-skill-line">
                      <span class="cand-skill">{{ sk.cn }}</span>
                      <span class="cand-kind">{{ kindCn(sk.kind, sk.name) }}</span>
                    </div>
                    <div class="cand-desc">{{ sk.desc }}</div>
                  </div>
                </div>
                <div class="cand-foot" v-if="c.generalDesc">
                  <GeneralDetail :text="c.generalDesc" @detail="(t) => showDetail('武将详情', t)" />
                </div>
              </div>
              </div>
            </template>
            </div>
            <div class="cand-actions">
              <el-button
                type="primary" size="large"
                :disabled="!pickedGeneral || (mePicked && pickedGeneral === me.general) || (mePicked && lordPickFrozen)"
                @click="confirmPick"
              >{{ mePicked ? '改 选 这 名 武 将' : '确 认 选 将' }}</el-button>
              <el-button
                v-if="!state.freeMode && !mePicked"
                type="warning" size="large" plain
                :disabled="!canReroll"
                @click="doReroll"
              >{{ canReroll ? '重 随 一 次' : '重随已用完' }}</el-button>
              <el-button v-if="mePicked && !lordPickFrozen" size="large" plain @click="cancelPick">
                取 消 选 择
              </el-button>
              <p v-if="mePicked && lordPickFrozen" class="hint">
                你已选择【{{ me.general }}】；其他玩家已开始选将，主公的武将不能再改选
              </p>
              <p v-else-if="mePicked" class="hint">
                你已选择【{{ me.general }}】，可以取消后重选，也可以直接点另一名武将改选
              </p>
              <p v-else-if="candidatesOld.length" class="hint">
                你已经重随过一次，上面两批候选都可以直接点选
              </p>
            </div>
            <div class="choosing-others">
              <span
                v-for="p in opponents"
                :key="p.seat"
                class="other-chip"
                :class="{ done: p.generalPicked }"
              >{{ p.name }} · {{ p.quit ? '已退出' : (p.generalPicked ? '已选择' : '选择中') }}</span>
            </div>
            </template>
          </template>
        </section>

        <!-- 对战中：本轮行动 -->
        <template v-else>
          <div class="stage-head">
            <div class="sh-left">
              <span class="sh-round">{{ roundLabel(state.round) }}</span>
              <span class="sh-phase" :class="'ph-' + state.phase">{{ state.phaseCn }}</span>
              <span class="sh-turn" v-if="currentPlayer">
                行动：{{ currentPlayer.name }}<i v-if="currentPlayer.general" class="sh-general">{{ currentPlayer.general }}</i>
              </span>
            </div>
            <div class="sh-right">
              <span class="stat-chip">
                存活 {{ state.stats ? state.stats.aliveCount : 0 }}/{{ state.stats ? state.stats.totalPlayers : 0 }}
              </span>
              <span class="stat-chip">伤害 {{ state.stats ? state.stats.totalDamage : 0 }}</span>
              <span class="stat-chip">阵亡 {{ state.stats ? state.stats.totalKills : 0 }}</span>
              <span class="stat-chip">牌堆 {{ state.deckCount }}</span>
              <span class="stat-chip">弃牌 {{ state.discardCount }}</span>
            </div>
          </div>

          <el-alert class="hint-bar" :type="hintType" :closable="false" show-icon :title="''">
            <template #title>
              <div class="hint-row">
                <span class="tip">{{ tip }}</span>
                <div class="pp-actions" v-if="pending && pending.yours">
                  <template v-if="isGuanshiMode">
                    <span class="pp-text">弃 2 张手牌强制命中（{{ selectedDiscards.length }}/2）</span>
                    <el-button size="small" type="danger" :disabled="selectedDiscards.length !== 2"
                               @click="confirmGuanshi">发动</el-button>
                    <el-button size="small" type="warning" @click="doRespond(null)">放弃</el-button>
                  </template>
                  <template v-else-if="isFeiyangMode">
                    <span class="pp-text">【飞扬】选一种判定跳过{{ feiyangJudge ? '：' + judgeLabel(feiyangJudge) : '' }}，弃 2 张手牌（{{ selectedDiscards.length }}/2）</span>
                    <el-button v-for="jid in (pending.options || [])" :key="jid" size="small"
                               :type="feiyangJudge === jid ? 'danger' : ''" @click="feiyangJudge = jid">
                      {{ judgeLabel(jid) }}
                    </el-button>
                    <el-button size="small" type="success"
                               :disabled="!feiyangJudge || selectedDiscards.length !== 2"
                               @click="confirmFeiyang">发动</el-button>
                    <el-button size="small" type="warning" @click="declineFeiyang">放弃</el-button>
                  </template>
                  <template v-else-if="isRespondMode">
                    <span class="pp-text">{{ respondHint }}</span>
                    <el-button v-if="canFireRespond" size="small" :type="fireRespond ? 'danger' : 'info'"
                               @click="fireRespond = !fireRespond">
                      {{ fireRespond ? '火杀已开（朱雀羽扇）' : '朱雀羽扇→火杀' }}
                    </el-button>
                    <el-button v-if="canJijiangResponse" size="small" type="success"
                               @click="callJijiangResponse">激将</el-button>
                    <el-button v-if="pending.type !== 'HUOGONG_SHOW'" size="small" type="warning"
                               @click="doRespond(null)">放弃</el-button>
                  </template>
                  <template v-else-if="isDiscardMode">
                    <span class="pp-text">超出上限，请弃置 {{ pending.need }} 张（{{ selectedDiscards.length }}）</span>
                    <el-button size="small" type="danger" @click="confirmDiscard">确认弃牌</el-button>
                  </template>
                </div>
              </div>
            </template>
          </el-alert>

          <div class="action-list" ref="actionBox">
            <div v-for="(l, i) in currentLines" :key="i" class="action-line">
              <span class="al-time">{{ l.time }}</span><span class="al-text">{{ l.text }}</span>
            </div>
            <div v-if="!currentLines.length" class="action-empty">本轮暂无战况……</div>
          </div>
        </template>
      </main>

      <!-- ④ 右侧：玩家聊天区 -->
      <aside class="chat" v-if="state.status !== 'WAITING'" :class="{ open: drawer === 'chat' }">
        <div class="pane-head">
          <span>玩家聊天</span>
          <button v-if="isNarrow" class="pane-close" title="收起" @click="drawer = ''">×</button>
        </div>
        <div class="chat-list" ref="chatBox">
          <div
            v-for="m in state.chat"
            :key="m.id"
            class="chat-line"
            :class="{
              mine: m.seat >= 0 && m.seat === state.mySeat,
              watcher: m.kind === 'WATCHER',
              system: m.kind === 'SYSTEM'
            }"
          >
            <span v-if="m.kind !== 'SYSTEM'" class="chat-name">{{ m.name }}</span>
            <span class="chat-text">{{ m.text }}</span>
          </div>
          <div v-if="!state.chat || !state.chat.length" class="chat-empty">还没有消息</div>
        </div>
        <div class="chat-presets" :class="{ collapsed: presetCollapsed }">
          <div class="chat-presets-head">
            <span class="chat-presets-label">快捷语</span>
            <button
              type="button"
              class="chat-presets-toggle"
              :aria-expanded="!presetCollapsed"
              :title="presetCollapsed ? '展开快捷语' : '收起快捷语'"
              @click="togglePresetCollapsed"
            >{{ presetCollapsed ? '展开' : '收起' }}</button>
          </div>
          <template v-if="!presetCollapsed">
            <button
              v-for="(t, i) in PRESET_CHATS"
              :key="'preset-' + i"
              type="button"
              class="chat-preset"
              :title="t"
              @click="sendPreset(t)"
            >{{ t }}</button>
          </template>
        </div>
        <div class="chat-input">
          <el-input
            v-model="chatText"
            size="small"
            placeholder="说点什么…"
            maxlength="50"
            @keyup.enter="doChat"
          />
          <el-button size="small" type="primary" :disabled="!chatText.trim()" @click="doChat">发送</el-button>
        </div>
      </aside>
    </div>

    <!-- ⑤ 底部：我的状态与装备区 -->
    <section class="self-bar" v-if="!isWatcher && state.status !== 'WAITING' && state.status !== 'CHOOSING' && me">
      <div class="self-info">
        <span class="self-name">{{ me.name }}</span>
        <span class="self-general">{{ me.general }}</span>
        <span v-if="me.kingdom" class="self-kingdom" :class="'k-' + kClass(me.kingdom)">{{ me.kingdom }}</span>
        <span
          v-for="sk in mySkills"
          :key="sk.name"
          class="self-skill"
          :title="sk.desc"
          @click.stop="showDetail(sk.cn, sk.desc)"
          :class="{ 'skill-used': (sk.name === me.skill && me.skillUsed)
            || (sk.name === 'XIONGLUAN' && me.xiongluanUsed)
            || (sk.name === 'LUANWU' && me.luanwuUsed)
            || (sk.name === 'QIMOU' && me.qimouUsed)
            || (sk.name === 'SHUANGXIONG' && me.shuangxiongUsed) }"
        >{{ sk.cn }}</span>
        <span v-if="me.tianrenMarks" class="self-mark" title="天任标记：达到体力上限时换 1 点体力上限并摸 2 张牌">天任 {{ me.tianrenMarks }}</span>
        <span v-if="hasShiDengAi" class="self-mark" title="势邓艾【屯田】：蓄力点 / 上限">
          蓄力 {{ me.shiCharge }}/{{ me.shiChargeMax }}
        </span>
        <span v-if="me.huashenRevealed" class="self-mark"
              :title="'化身牌：' + ((me.huashenCards || []).join('、') || '仅本人可见')">
          化身 {{ me.huashenRevealed }}<template v-if="me.huashenSkill">（{{ me.huashenSkill }}）</template>
        </span>
        <span v-if="mySkillNames.includes('JUZHAN')" class="self-mark"
              title="严颜【拒战】：阳 / 阴转换技">
          拒战·{{ me.juzhanYang ? '阳' : '阴' }}
        </span>
        <span v-if="(me.huangMarks || 0) > 0" class="self-mark" title="神·张角【异兆】：黄标记">
          黄 {{ me.huangMarks }}
        </span>
        <span v-if="mySkillNames.includes('LIESHI') && me.lieshiUsed" class="self-mark"
              title="族荀采【烈誓】：本出牌阶段已发动">
          烈誓已用
        </span>
        <span v-if="mySkillNames.includes('GUANGU')" class="self-mark"
              title="族钟琰【观骨】当前阴阳；X 为上次【观骨】观看的张数：回合内首次使用牌名字数等于 X 的牌时，【啸咏】视为未发动【观骨】">
          观骨·{{ me.guanguYang ? '阳' : '阴' }} X={{ me.guanguViewed || '—' }}
        </span>
        <span v-if="mySkillNames.includes('GUANGU') && myTurn" class="self-mark"
              :title="'首出记录：本回合已使用过的牌名字数（已=出现过，未=还没用过）。【啸咏】X=' + (me.guanguViewed || 0) + '：使用牌名字数等于 X 的牌时视为未发动【观骨】（每回合限一次）'"
              @click.stop="showDetail('观骨 · 首出记录', shouchuDetailText())">
          首出 {{ lenUsedText(1) }} {{ lenUsedText(2) }} {{ lenUsedText(3) }} {{ lenUsedText(4) }}
        </span>
        <span v-if="mySkillNames.includes('BAOZU') && me.baozuUsed" class="self-mark"
              title="族钟琰【保族】限定技已发动">保族已用</span>
        <span v-if="(me.shenjunCount || 0) > 0" class="self-mark"
              title="族荀淑【神君】已展示的同名手牌">神君 {{ me.shenjunCount }}</span>
        <span v-if="mySkillNames.includes('BOLONG') && me.bolongUsed" class="self-mark"
              title="族王淩【驳龙】本出牌阶段已发动">驳龙已用</span>
        <span v-if="me.jiufaCount" class="self-mark" title="九伐：已累计的不同牌名数量，满 9 个可以亮牌">九伐 {{ me.jiufaCount }}/9</span>
        <span v-if="me.ruxianActive" class="self-mark" title="儒贤生效中：彰才对所有点数生效">儒贤</span>
        <span v-if="hasXingtu" class="self-mark xingtu-mark"
              title="行图：X 为你使用的上一张牌的点数；使用 X 的约数点数牌摸 1 张，使用 X 倍数的非转化【杀】无次数限制">
          行图 X={{ me.lastUsedPoint || '—' }}
        </span>
        <span v-if="me.pojunCount" class="self-mark pojun-mark"
              title="破军：扣置在武将牌旁的牌，当前回合结束后归还">破军 {{ me.pojunCount }}</span>
        <span v-if="me.chuangCount" class="self-mark chuang-mark"
              title="不屈【创】：置于武将牌上的牌；出现相同点数时不再触发不屈，手牌上限等于【创】数">创 {{ me.chuangCount }}</span>
        <span v-if="me.duanmaiActive" class="self-mark duanmai-mark"
              title="断脉生效：本回合不能成为【桃】或【桃园结义】的目标">断脉·封桃</span>
        <span v-else-if="me.duanmaiArmed" class="self-mark duanmai-mark"
              title="断脉待发：你的下回合开始时生效">断脉·待发</span>
        <span v-if="me.flipped" class="self-mark flip-mark"
              title="背面朝上：下次回合开始翻回正面并跳过该回合；【解围】在翻回正面时触发">背面</span>
        <span v-if="me.handLocked" class="self-mark duanmai-mark"
              title="雄乱：本回合不能使用或打出手牌">雄乱·封手</span>
        <span v-if="me.judgeDisabled" class="self-mark duanmai-mark"
              title="雄乱：判定区已废除">判定废除</span>
        <span v-if="me.equipDisabled" class="self-mark duanmai-mark"
              title="雄乱：装备区已废除">装备废除</span>
        <span v-if="me.qimouX" class="self-mark xingtu-mark"
              title="奇谋：本回合计算距离 -X，并可多用 X 张【杀】">奇谋 X={{ me.qimouX }}</span>
        <GeneralDetail v-if="me.generalDesc" :text="me.generalDesc" @detail="(t) => showDetail('武将详情' + (me.general ? ' · ' + me.general : ''), t)" />
        <span class="self-hp" :title="`体力 ${me.hp} / 上限 ${me.maxHp}`">
          <template v-if="me.maxHp <= 6">
            <span v-for="i in me.maxHp" :key="i" class="heart" :class="{ empty: i > me.hp }">♥</span>
          </template>
          <span v-else class="hp-compact">♥×{{ me.hp }}（上限{{ me.maxHp }}）</span>
        </span>
      </div>
      <div class="self-equips">
        <span class="eq-label">装备</span>
        <span
          class="eq-slot"
          v-for="slot in 5"
          :key="slot"
          :class="{ filled: equipFilled(slot), pickable: equipPickable(slot), picked: equipPicked(slot) }"
          :title="equipPickable(slot) ? equipPickHint(slot) : equipDesc(slot)"
          @click="onEquipClick(slot)"
        >
          {{ equipLabel(slot) }}
        </span>
      </div>
      <div class="self-judges" v-if="me.judges && me.judges.length">
        <span class="eq-label">判定</span>
        <span v-for="j in me.judges" :key="j.id" class="judge" :title="j.desc" @click="showDetail(j.typeCn, j.desc)">{{ j.typeCn }}</span>
      </div>
    </section>

    <!-- ⑤ 底部：手牌 -->
    <footer class="hand-bar" v-if="!isWatcher && state.status !== 'WAITING' && state.status !== 'CHOOSING'">
      <div class="hand">
        <PlayingCard
          v-for="c in state.hand"
          :key="c.id"
          :card="c"
          :selected="(selectedCard && selectedCard.id === c.id) || selectedDiscards.includes(c.id) || pairCards.includes(c.id) || skillCards.includes(c.id)"
          :disabled="isDisabled(c)"
          :glow="respondGlow(c)"
          @click="onCardClick"
          @dblclick="onCardDblClick"
          @detail="showCardDetail"
        />
        <div v-if="!state.hand.length" class="no-hand">暂无手牌</div>
        <!-- 木牛流马下的粮：能像手牌一样使用 / 打出，但不算手牌 -->
        <div v-if="(state.liang || []).length" class="liang-shelf">
          <span class="liang-tag" title="木牛流马下的粮：可以像手牌一样使用或打出，不计入手牌数与弃牌阶段">
            粮 {{ state.liang.length }}
          </span>
          <PlayingCard
            v-for="c in state.liang"
            :key="'liang-' + c.id"
            :card="c"
            :liang="true"
            :selected="(selectedCard && selectedCard.id === c.id) || selectedDiscards.includes(c.id) || pairCards.includes(c.id) || skillCards.includes(c.id)"
            :disabled="liangMode || isDisabled(c)"
            :glow="respondGlow(c)"
            @click="onLiangClick"
            @dblclick="onCardDblClick"
            @detail="showCardDetail"
          />
        </div>
      </div>
      <div class="ops" :class="{ 'liang-ops': liangMode }">
        <template v-if="isStarMode">
          <span class="pp-text">
            {{ isShelieMode ? '请在涉猎面板中完成选牌'
              : isGongxinMode ? '请在攻心面板中选择红桃牌并处置'
              : isShensuMode || isShensuTargetMode ? '请在神速面板中完成选择'
              : isJushouMode || isJushouChoiceMode ? '请在据守面板中完成选择'
              : isJieweiMode ? '请在解围面板中完成选择'
              : isPojunMode ? '请在破军面板中完成选择'
              : isXiangleMode ? '请在【享乐】面板中选择是否弃置基本牌'
              : isFangquanMode ? '请在【放权】面板中选择是否跳过出牌阶段'
              : isFangquanEndMode ? '请在【放权】面板中选择手牌和额外回合目标'
              : isJijiangMode ? '请在【激将】面板中选择是否打出【杀】'
              : jijiangMode ? '请在【激将】面板中选择【杀】的目标'
              : zhibaaMode ? '请在【制霸】面板中选择拼点牌'
              : isZhibaaAcceptMode ? '请在【制霸】面板中选择是否接受拼点'
              : isZhibaaRespMode ? '请在【制霸】面板中选择拼点牌'
              : shiTuntianMode ? '请在【屯田】面板中选择蓄力点和目标'
              : zhijianMode ? '请在【直谏】面板中选择装备牌和目标'
              : isShiJixiMode ? '请在【急袭】面板中选择弃牌和目标'
              : isGuzhengMode ? '请在【固政】面板中选择要返还的牌'
              : isFarmerRewardMode ? '请在【斗地主】面板中选择农民阵亡奖励'
              : isHuashenMode ? '请在【化身】面板中选择亮出的化身牌'
              : isXinshengMode ? '请在【新生】面板中选择是否置入化身牌'
              : isJuzhanAskMode ? '请在【拒战】面板中选择是否发动'
              : isSanshaoMode ? '请在【三首】面板中选择是否亮牌'
              : isSijunMode ? '请在【肆军】面板中选择是否发动'
              : isTianjieMode ? '请在【天劫】面板中选择目标'
              : lieshiMode ? '请在【烈誓】面板中选择选项和目标'
              : isLieshiOtherMode ? '请在【烈誓】面板中选择另一项'
              : isDaojieMode ? '请在【蹈节】面板中选择代价和同族角色'
              : isGuanguChooseMode ? '请在【观骨】面板中选择一张观看牌'
              : guanguStartMode ? '请在【观骨】面板中选择阴阳和目标'
              : isShenjunMode ? '请在【神君】面板中选择牌名和目标'
              : isBaozuMode ? '请在【保族】面板中选择是否发动'
              : isBolongChoiceMode ? '请在【驳龙】面板中选择一项'
              : isBolongGiveMode ? '请在【驳龙】面板中交给目标一张牌'
              : isBolongTakeMode ? '请在【驳龙】面板中选择交给对方的牌'
              : bolongStartMode ? '请在【驳龙】面板中选择目标'
              : '请在七星面板中完成选牌' }}
          </span>
        </template>
        <template v-else-if="endPhaseWaiting">
          <template v-if="endSkillMode">
            <span class="pp-text">
              {{ endSkillMode === 'KUANGFENG' ? '狂风：选择 1 名角色' : `大雾：选择至多 ${me.starCount} 名角色（已选 ${endSkillTargets.length}）` }}
            </span>
            <el-button size="small" type="danger" :disabled="!endSkillReady" @click="confirmEndSkill">
              确认{{ endSkillMode === 'KUANGFENG' ? '狂风' : '大雾' }}
            </el-button>
            <el-button size="small" @click="cancelEndSkill">取消</el-button>
          </template>
          <template v-else>
            <el-button v-if="canKuangfeng" size="small" type="warning" @click="enterEndSkill('KUANGFENG')">
              狂风
            </el-button>
            <el-button v-if="canDawu" size="small" type="warning" plain @click="enterEndSkill('DAWU')">
              大雾
            </el-button>
            <el-button type="primary" @click="doEndPhase">结束回合</el-button>
          </template>
        </template>
        <template v-else-if="!isRespondMode && !isDiscardMode && !isGuanshiMode">
          <template v-if="liangMode">
            <el-button size="small" type="primary" :disabled="!liangCard" @click="doLiang(null)">
              {{ liangCard ? '粮留在我这' : '先点一张手牌' }}
            </el-button>
            <el-button
              v-for="t in liangTargets"
              :key="t.seat"
              size="small"
              :disabled="!liangCard"
              title="将整张木牛流马及其中全部粮交给该角色"
              @click="doLiang(t.seat)"
            >寄宝给 {{ t.name }}</el-button>
            <el-button size="small" @click="cancelLiang">取消补粮</el-button>
          </template>
          <template v-else-if="skillMode">
            <el-button size="small" :type="skillReady ? 'danger' : 'info'"
                       :disabled="!skillReady" @click="confirmSkill">
              {{ skillLabel }}
            </el-button>
            <el-button size="small" @click="cancelSkill">取消技能</el-button>
          </template>
          <template v-else>
            <el-button v-if="canPair" size="small" :type="pairMode ? 'warning' : 'info'"
                       @click="togglePair">
              {{ pairMode ? '退出丈八' : '丈八蛇矛' }}
            </el-button>
            <el-button v-if="canFan" size="small" :type="fanMode ? 'danger' : 'info'"
                       @click="toggleFan">
              {{ fanMode ? '退出火杀' : '朱雀羽扇→火杀' }}
            </el-button>
            <el-button v-if="canUseSkill" size="small" type="warning" @click="enterSkill">
              发动【{{ me.skillCn }}】
            </el-button>
            <el-button v-if="canRecast" size="small" type="success" plain @click="doRecast">重铸</el-button>
            <el-button v-if="canLiang" size="small" type="warning" plain @click="enterLiang">补粮</el-button>
            <el-button v-if="canHuangtian" size="small" type="warning" plain @click="enterHuangtian">
              黄天
            </el-button>
            <el-button v-if="canZhibaa" size="small" type="warning" plain @click="openZhibaa">
              制霸
            </el-button>
            <el-button type="primary" :disabled="!canUse" @click="doPlay">{{ useLabel }}</el-button>
            <el-button :disabled="!canEndPlay" @click="doEndPlay">结束出牌</el-button>
          </template>
        </template>
        <template v-else-if="isDiscardMode">
          <el-button type="danger" :disabled="selectedDiscards.length !== pending.need" @click="confirmDiscard">
            确认弃牌
          </el-button>
        </template>
      </div>
    </footer>

    <!-- 结束弹窗 -->
    <el-dialog v-model="overVisible" title="对局结束" width="380px" :close-on-click-modal="false">
      <div class="over">
        <div class="winner">{{ state.winner }} 获胜</div>
        <div class="my-role-final">你的身份：{{ state.myRoleCn }}</div>
        <template v-if="state.douDizhu">
          <div class="my-role-final">底分 {{ state.baseScore }} 分场（底注 1000 豆，地主输赢翻倍）</div>
          <div v-if="beansAfter != null" class="my-role-final">欢乐豆余额：{{ beansAfter }}</div>
        </template>
      </div>
      <template #footer>
        <el-button type="primary" @click="backToLobby">返回大厅</el-button>
      </template>
    </el-dialog>

    <!-- 触屏/移动端：点按查看技能、卡牌、装备、武将详情（桌面端悬停 title 的等价交互） -->
    <div v-if="detailPopup" class="detail-mask" @click.self="detailPopup = null">
      <div class="detail-panel">
        <div class="detail-title">{{ detailPopup.title }}</div>
        <div class="detail-body">{{ detailPopup.text }}</div>
        <div class="detail-actions">
          <el-button type="primary" size="small" @click="detailPopup = null">关闭</el-button>
        </div>
      </div>
    </div>

    <!-- 顺手牵羊 / 过河拆桥：挑一张牌 -->
    <div v-if="pickMode && pickTarget" class="pick-mask">
      <div class="pick-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="pick-title">{{ pending.prompt }}</div>
        <div class="pick-sub">点一张牌拿走 / 拆掉，手牌则随机抽一张</div>
        <div class="pick-list">
          <button v-if="pickTarget.handCount > 0" class="pick-item hand" @click="doPick(-1)">
            <span class="pi-name">手牌 · 随机 1 张</span>
            <span class="pi-meta">对方手牌 {{ pickTarget.handCount }} 张，看不到具体牌面</span>
          </button>
          <button v-for="e in pickTarget.equips" :key="e.id" class="pick-item" @click="doPick(e.id)">
            <span class="pi-name">装备 · {{ e.typeCn }}</span>
            <span class="pi-meta">{{ e.desc }}</span>
          </button>
          <button v-for="j in pickTarget.judges" :key="j.id" class="pick-item" @click="doPick(j.id)">
            <span class="pi-name">判定 · {{ j.typeCn }}</span>
            <span class="pi-meta">{{ j.desc }}</span>
          </button>
        </div>
      </div>
    </div>

    <!-- 五谷丰登：从亮出的牌里选 1 张 -->
    <div v-if="isWuguMode" class="pick-mask">
      <div class="pick-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="pick-title">【五谷丰登】选择 1 张</div>
        <div class="pick-sub">使用者先选，其余角色按座位顺序各选 1 张；选完自动轮到下一个人</div>
        <div class="pick-list">
          <button v-for="c in wuguCards" :key="'wg-' + c.id" class="pick-item" @click="doPick(c.id)">
            <span class="pi-name">{{ c.typeCn }}<template v-if="c.label"> · {{ c.label }}</template></span>
            <span class="pi-meta">{{ c.desc }}</span>
          </button>
        </div>
      </div>
    </div>

    <!-- 神·诸葛亮【七星】：起始选牌 / 摸牌阶段替换 -->
    <div v-if="isQixingInit || isQixingReplace" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【七星】{{ isQixingInit ? '起始手牌' : '摸牌阶段替换' }}</div>
        <div class="star-sub">
          {{ isQixingInit
            ? '从 11 张起始手牌中选择 4 张作为手牌，其余置于武将牌旁成为【星】'
            : '选择等量的手牌与【星】交换；也可以直接跳过' }}
        </div>
        <div class="star-section">
          <div class="star-label">
            手牌 · 已选 {{ qixingHand.length }}<template v-if="!isQixingInit"> / 最多 {{ starMax }}</template>
          </div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'qh-' + c.id"
              :card="c"
              :selected="qixingHand.includes(c.id)"
              @click="toggleQixingHand(c.id)"
            />
          </div>
        </div>
        <div v-if="isQixingReplace" class="star-section">
          <div class="star-label">【星】 · 已选 {{ qixingStars.length }} / 最多 {{ starMax }}</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in (me && me.stars) || []"
              :key="'qs-' + c.id"
              :card="c"
              :selected="qixingStars.includes(c.id)"
              @click="toggleQixingStar(c.id)"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!starReady" @click="confirmQixing">
            {{ starLabel }}
          </el-button>
          <el-button v-if="isQixingReplace" @click="skipQixing">跳过替换</el-button>
        </div>
      </div>
    </div>

    <!-- 神·吕蒙【涉猎】 -->
    <div v-if="isShelieMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【涉猎】牌堆顶 5 张</div>
        <div class="star-sub">选择要获得的牌，每种花色至多 1 张；不选择则改为正常摸 2 张。</div>
        <div class="star-section">
          <div class="star-label">已选 {{ shelieSelected.length }} / 最多 {{ pending.maxNeed || shelieSuits.length }}</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in shelieCards"
              :key="'shelie-' + c.id"
              :card="c"
              :selected="shelieSelected.includes(c.id)"
              :disabled="false"
              @click="toggleShelieCard(c)"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!shelieSelected.length" @click="confirmShelie">
            获得这 {{ shelieSelected.length }} 张牌
          </el-button>
          <el-button @click="skipShelie">不发动，摸 2 张</el-button>
        </div>
      </div>
    </div>

    <!-- 神·吕蒙【攻心】 -->
    <div v-if="isGongxinMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【攻心】{{ gongxinTarget ? gongxinTarget.name : '目标' }}的手牌</div>
        <div class="star-sub">可选择一张红桃牌：弃置，或放到牌堆顶；也可以放弃处置。</div>
        <div class="star-section">
          <div class="star-label">
            手牌 {{ gongxinHand.length }} 张
            <template v-if="gongxinCardData">
              · 已选 {{ gongxinCardData.displayName }}（{{ gongxinCardData.label }}）
            </template>
          </div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in gongxinHand"
              :key="'gongxin-' + c.id"
              :card="c"
              :selected="gongxinCard === c.id"
              :disabled="!gongxinHeartIds.has(c.id)"
              @click="toggleGongxinCard(c)"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!gongxinCard" @click="resolveGongxin('DISCARD')">
            弃置这张牌
          </el-button>
          <el-button type="warning" :disabled="!gongxinCard" @click="resolveGongxin('TOP')">
            置于牌堆顶
          </el-button>
          <el-button @click="resolveGongxin('GIVE_UP')">放弃处置</el-button>
        </div>
      </div>
    </div>

    <!-- 郭嘉【遗计】：观看牌堆顶两张，逐张交给角色 -->
    <div v-if="isYijiMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【遗计】牌堆顶 {{ yijiCards.length }} 张</div>
        <div class="star-sub">
          先点一张牌，再点一名角色交给他（可以是自己）；剩下的牌也可以直接放弃。
        </div>
        <div class="star-section">
          <div class="star-label">
            亮出的牌
            <template v-if="yijiPicked">· 已选 {{ yijiPicked.displayName }}（{{ yijiPicked.label }}）</template>
          </div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in yijiCards"
              :key="'yiji-' + c.id"
              :card="c"
              :selected="yijiCard === c.id"
              @click="yijiCard = c.id"
            />
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">交给谁</div>
          <div class="star-targets">
            <button
              v-for="p in state.players"
              :key="'yiji-p-' + p.seat"
              class="pick-item"
              :class="{ on: yijiTarget === p.seat }"
              :disabled="!p.alive"
              @click="p.alive && (yijiTarget = p.seat)"
            >
              <span class="pi-name">{{ p.name }}<template v-if="p.you">（自己）</template></span>
              <span class="pi-meta">体力 {{ p.hp }}/{{ p.maxHp }} · 手牌 {{ p.handCount }}<template v-if="p.shiChargeMax > 0"> · 蓄力 {{ p.shiCharge }}/{{ p.shiChargeMax }}</template></span>
            </button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary"
                     :disabled="!yijiCard || yijiTarget === null"
                     @click="confirmYiji">交给这名角色</el-button>
          <el-button @click="giveUpYiji">放弃剩余</el-button>
        </div>
      </div>
    </div>

    <!-- 许褚【裸衣】：摸牌阶段少摸一张，换本回合杀 / 决斗伤害 +1 -->
    <div v-if="isLuoyiMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【裸衣】</div>
        <div class="star-sub">
          摸牌阶段，你可以少摸一张牌；若如此做，本回合你使用【杀】或【决斗】造成的伤害 +1。
        </div>
        <div class="luoyi-note">
          当前手牌 {{ me ? me.handCount : 0 }} 张 · 本回合
          <template v-if="me && me.luoyiActive">已发动</template>
          <template v-else>未发动</template>
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseLuoyi(true)">发动裸衣（摸 1 张）</el-button>
          <el-button @click="chooseLuoyi(false)">不发动（正常摸 2 张）</el-button>
        </div>
      </div>
    </div>

    <!-- 祝融【烈刃】：用杀造成伤害后，选一张手牌与目标拼点 -->
    <div v-if="isLierenMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【烈刃】拼点</div>
        <div class="star-sub">
          你使用【杀】对【{{ lierenTargetName }}】造成伤害，可选一张手牌与其拼点：
          点数大者赢，你赢了可获得其一张牌。拼点牌会进入弃牌堆。
        </div>
        <div class="star-section">
          <div class="star-label">选择拼点牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'lr-' + c.id"
              :card="c"
              :selected="lierenCard === c.id"
              @click="lierenCard = c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!lierenCard" @click="confirmLieren">拼点</el-button>
          <el-button @click="giveUpLieren">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 祝融【烈刃】：被拼点的一方选牌 -->
    <div v-if="isLierenRespMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【烈刃】被拼点</div>
        <div class="star-sub">
          【{{ lierenOppName }}】亮出 {{ lierenRevealedText }}，请选一张手牌拼点：
          点数大者赢，对方赢会获得你一张牌。
        </div>
        <div class="star-section">
          <div class="star-label">选择拼点牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'lrr-' + c.id"
              :card="c"
              :selected="lierenCard === c.id"
              @click="lierenCard = c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!lierenCard" @click="confirmLieren">拼点</el-button>
        </div>
      </div>
    </div>

    <!-- 于吉【蛊惑】：扣置手牌、声明牌名、指定质疑者与目标 -->
    <div v-if="guhuoMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【蛊惑】</div>
        <div class="star-sub">
          扣置一张手牌并声明一种基本牌或普通锦囊牌，令一名其他角色选择是否质疑。
          质疑错误者失去 1 点体力，此牌仍按声明结算；质疑正确则此牌作废，质疑者摸一张牌。
          手牌足够时可在同一出牌阶段多次发动（标于吉）。
        </div>
        <div class="star-section">
          <div class="star-label">选择扣置的手牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'gh-' + c.id"
              :card="c"
              :selected="guhuoCard === c.id"
              @click="guhuoCard = c.id"
            />
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">声明牌名</div>
          <div class="tuxi-seats">
            <el-button
              v-for="t in GUHUO_TYPES"
              :key="'ght-' + t.value"
              size="small"
              :type="guhuoType === t.value ? 'primary' : 'default'"
              @click="pickGuhuoType(t.value)"
            >{{ t.label }}</el-button>
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">选择质疑者</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in guhuoSeats"
              :key="'ghq-' + p.seat"
              size="small"
              :type="guhuoQuestioner === p.seat ? 'primary' : 'default'"
              @click="guhuoQuestioner = p.seat"
            >{{ p.name }}</el-button>
          </div>
        </div>
        <div v-if="guhuoNeedTarget" class="star-section">
          <div class="star-label">选择目标</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in guhuoTargetSeats"
              :key="'ghtg-' + p.seat"
              size="small"
              :type="guhuoTargets.includes(p.seat) ? 'primary' : 'default'"
              @click="toggleGuhuoTarget(p.seat)"
            >{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!guhuoReady" @click="confirmGuhuo">发动蛊惑</el-button>
          <el-button @click="cancelGuhuo">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 于吉【蛊惑】：质疑者选择是否质疑 -->
    <div v-if="isGuhuoAskMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【蛊惑】是否质疑？</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseGuhuoAsk(true)">质疑</el-button>
          <el-button type="primary" @click="chooseGuhuoAsk(false)">不质疑</el-button>
        </div>
      </div>
    </div>

    <!-- 荀彧【驱虎】/ 太史慈【天义】：被拼点者选牌 -->
    <div v-if="isPindianRespMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【{{ isQuhuRespMode ? '驱虎' : '天义' }}】拼点</div>
        <div class="star-sub">
          【{{ pindianOppName }}】亮出 {{ pindianRevealedText }}，请选一张手牌拼点：
          点数大者赢，拼点牌会进入弃牌堆。
        </div>
        <div class="star-section">
          <div class="star-label">选择拼点牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'pd-' + c.id"
              :card="c"
              :selected="pindianCard === c.id"
              @click="pindianCard = c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!pindianCard" @click="confirmPindian">拼点</el-button>
        </div>
      </div>
    </div>

    <!-- 荀彧【驱虎】：拼点赢后选择伤害目标 -->
    <div v-if="isQuhuDamageMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【驱虎】选择伤害目标</div>
        <div class="star-sub">令被拼点角色对其攻击范围内你选择的一名其他角色造成 1 点伤害。</div>
        <div class="star-actions">
          <el-button
            v-for="p in quhuDamageSeats"
            :key="'qd-' + p.seat"
            type="danger"
            @click="chooseQuhuDamage(p.seat)"
          >{{ p.name }}（{{ p.hp }} 血）</el-button>
        </div>
      </div>
    </div>

    <!-- 荀彧【节命】：选择摸牌角色 -->
    <div v-if="isJiemingMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【节命】选择角色</div>
        <div class="star-sub">令一名角色将手牌摸至体力上限（至多摸至 5 张）。</div>
        <div class="star-actions">
          <el-button
            v-for="p in jiemingSeats"
            :key="'jm-' + p.seat"
            type="primary"
            @click="chooseJieming(p.seat)"
          >{{ p.name }}（{{ p.handCount }}/{{ Math.min(5, p.maxHp) }}）</el-button>
        </div>
      </div>
    </div>

    <!-- 庞统【涅槃】：是否发动限定技 -->
    <div v-if="isNieyuMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【涅槃】是否发动？</div>
        <div class="star-sub">
          限定技：弃置你区域里的所有牌，复原武将牌，回复至 3 点体力并摸三张牌。
        </div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseNieyu(true)">发动涅槃</el-button>
          <el-button @click="chooseNieyu(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 颜良文丑【双雄】：是否放弃摸牌并判定 -->
    <div v-if="isShuangxiongMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【双雄】是否放弃摸牌？</div>
        <div class="star-sub">
          放弃摸牌并进行判定，获得判定牌；本回合可将与判定牌颜色不同的一张手牌当【决斗】使用。
        </div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseShuangxiong(true)">放弃摸牌，判定</el-button>
          <el-button @click="chooseShuangxiong(false)">正常摸牌</el-button>
        </div>
      </div>
    </div>

    <!-- 姜维【志继】：觉醒选项 -->
    <div v-if="isZhijiMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【志继】觉醒</div>
        <div class="star-sub">选择一项，然后减 1 点体力上限并获得「观星」：</div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseZhiji(1)">回复 1 点体力</el-button>
          <el-button type="warning" @click="chooseZhiji(2)">摸两张牌</el-button>
        </div>
      </div>
    </div>

    <!-- 刘禅【享乐】：使用者弃一张基本牌，否则此【杀】无效 -->
    <div v-if="isXiangleMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【享乐】此【杀】对刘禅是否无效？</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard
              v-for="c in xiangleCards"
              :key="'xl-' + c.id"
              :card="c"
              :selected="xiangleCardId === c.id"
              @click="xiangleCardId = xiangleCardId === c.id ? null : c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!xiangleCardId" @click="confirmXiangle">
            弃置并正常结算
          </el-button>
          <el-button type="warning" @click="skipXiangle">不弃置（此【杀】无效）</el-button>
        </div>
      </div>
    </div>

    <!-- 刘禅【放权】：是否跳过出牌阶段 -->
    <div v-if="isFangquanMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【放权】是否跳过出牌阶段？</div>
        <div class="star-sub">
          若跳过，本回合结束时可以弃置一张手牌，令一名其他角色获得一个额外的回合。
        </div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseFangquan(true)">跳过出牌阶段</el-button>
          <el-button @click="chooseFangquan(false)">正常出牌</el-button>
        </div>
      </div>
    </div>

    <!-- 刘禅【放权】：结束阶段弃牌 + 选目标 -->
    <div v-if="isFangquanEndMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【放权】令一名其他角色获得额外回合</div>
        <div class="star-sub">弃置一张手牌，然后选择一名其他角色；也可以放弃。</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'fqe-' + c.id"
              :card="c"
              :selected="fangquanEndCard === c.id"
              @click="fangquanEndCard = fangquanEndCard === c.id ? null : c.id"
            />
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">额外回合</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in fangquanTargets"
              :key="'fqt-' + p.seat"
              size="small"
              :type="fangquanEndTarget === p.seat ? 'primary' : 'default'"
              @click="fangquanEndTarget = p.seat"
            >{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!fangquanEndCard || fangquanEndTarget == null"
                     @click="confirmFangquanEnd">确认</el-button>
          <el-button @click="skipFangquanEnd">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 主公技【激将】：蜀势力角色选择是否打出【杀】 -->
    <div v-if="isJijiangMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【激将】是否为主公打出【杀】？</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard
              v-for="c in jijiangCards"
              :key="'jj-' + c.id"
              :card="c"
              @click="chooseJijiangCard(c.id)"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="warning" @click="declineJijiang">不出【杀】</el-button>
        </div>
      </div>
    </div>

    <!-- 【激将】：出牌阶段选择【杀】的目标 -->
    <div v-if="jijiangMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【激将】选择【杀】的目标</div>
        <div class="star-sub">令其他蜀势力角色打出一张【杀】，视为由你使用。</div>
        <div class="tuxi-seats">
          <el-button
            v-for="p in jijiangTargets"
            :key="'jjt-' + p.seat"
            size="small"
            :type="jijiangTarget === p.seat ? 'primary' : 'default'"
            @click="jijiangTarget = p.seat"
          >{{ p.name }}</el-button>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="jijiangTarget == null" @click="confirmJijiang">
            发动激将
          </el-button>
          <el-button @click="jijiangMode = false">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 孙策【制霸】：吴势力角色选择拼点牌 -->
    <div v-if="zhibaaMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【制霸】与孙策拼点</div>
        <div class="star-sub">选择一张手牌亮出；拼点没赢时孙策获得两张拼点牌。</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'zb-' + c.id"
              :card="c"
              :selected="zhibaaCardId === c.id"
              @click="zhibaaCardId = zhibaaCardId === c.id ? null : c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!zhibaaCardId" @click="confirmZhibaa">
            发起拼点
          </el-button>
          <el-button @click="zhibaaMode = false">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 孙策【制霸】：是否拒绝拼点 -->
    <div v-if="isZhibaaAcceptMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【制霸】是否接受拼点？</div>
        <div class="star-sub">你已发动【魂姿】，可以拒绝这次拼点。</div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseZhibaaAccept(true)">接受</el-button>
          <el-button @click="chooseZhibaaAccept(false)">拒绝</el-button>
        </div>
      </div>
    </div>

    <!-- 孙策【制霸】：选择拼点牌 -->
    <div v-if="isZhibaaRespMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【制霸】选择一张手牌拼点</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard
              v-for="c in zhibaaRespCards"
              :key="'zbr-' + c.id"
              :card="c"
              :selected="zhibaaRespCardId === c.id"
              @click="zhibaaRespCardId = zhibaaRespCardId === c.id ? null : c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!zhibaaRespCardId" @click="confirmZhibaaResp">
            确认拼点
          </el-button>
        </div>
      </div>
    </div>

    <!-- 左慈【化身】：回合开始 / 结束后更换亮出的化身牌 -->
    <div v-if="isHuashenMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【化身】选择亮出的化身牌</div>
        <div class="star-sub">
          {{ pending.prompt }}。选择武将与技能后亮出，性别、势力也随之改变。
        </div>
        <div class="star-section">
          <div class="star-label">选择化身武将</div>
          <div class="tuxi-seats">
            <el-button
              v-for="g in huashenOptions"
              :key="'hs-' + g"
              size="small"
              :type="huashenChoice === g ? 'primary' : 'default'"
              @click="pickHuashenGeneral(g)"
            >{{ g }}</el-button>
          </div>
        </div>
        <div class="star-section" v-if="huashenSkillOptions.length">
          <div class="star-label">选择该武将的一个技能</div>
          <div class="tuxi-seats">
            <el-button
              v-for="sk in huashenSkillOptions"
              :key="'hsk-' + sk"
              size="small"
              :type="huashenSkillChoice === sk ? 'primary' : 'default'"
              @click="huashenSkillChoice = sk"
            >{{ sk }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!huashenCanConfirm"
                     @click="doHuashen(huashenChoice, huashenSkillChoice)">亮出此化身</el-button>
          <el-button @click="doHuashen(null, null)">保持不变</el-button>
        </div>
      </div>
    </div>

    <!-- 左慈【新生】：受伤后是否扩充化身牌堆 -->
    <div v-if="isXinshengMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【新生】是否置入一张化身牌？</div>
        <div class="star-sub">{{ pending.prompt }}新化身牌会在之后回合开始 / 结束时可以亮出。</div>
        <div class="star-actions">
          <el-button type="danger" @click="doXinsheng(true)">置入化身牌</el-button>
          <el-button @click="doXinsheng(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 严颜【拒战】：阳 / 阴是否发动 -->
    <div v-if="isJuzhanAskMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">
          {{ pending.type === 'JUZHAN_YANG' ? '【拒战·阳】' : '【拒战·阴】' }}
        </div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button type="danger" @click="doJuzhan(true)">发动拒战</el-button>
          <el-button @click="doJuzhan(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 神·张角【三首】：亮牌尝试防止伤害 -->
    <div v-if="isSanshaoMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【三首】是否亮出牌堆顶三张牌？</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard v-for="c in sanshaoCards" :key="'ss-' + c.id" :card="c" />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="danger" @click="doSanshao(true)">发动三首</el-button>
          <el-button @click="doSanshao(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 神·张角【肆军】：准备阶段是否发动 -->
    <div v-if="isSijunMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【肆军】是否发动？</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button type="danger" @click="doSijun(true)">移去所有黄并发动</el-button>
          <el-button @click="doSijun(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 神·张角【天劫】：选择至多三名角色 -->
    <div v-if="isTianjieMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【天劫】选择至多 3 名其他角色</div>
        <div class="star-sub">{{ pending.prompt }}（已选 {{ tianjieTargets.length }}/3）</div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button v-for="s in (pending.seatOptions || [])" :key="'tj-' + s" size="small"
                       :type="tianjieTargets.includes(s) ? 'primary' : 'default'"
                       @click="toggleTianjieTarget(s)">
              {{ (state.players.find(p => p.seat === s) || {}).name || ('座位' + s) }}
            </el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="danger" @click="doTianjie">发动天劫</el-button>
          <el-button @click="doTianjieTargetsEmpty">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 族荀采【烈誓】：主动选择一项与一名角色 -->
    <div v-if="lieshiMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【烈誓】选择一项</div>
        <div class="star-sub">然后令一名角色从另外两项中选择一项执行。</div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button :type="lieshiOption === 1 ? 'primary' : 'default'" @click="lieshiOption = 1">1. 废除判定区并受 1 点火焰伤害</el-button>
            <el-button :type="lieshiOption === 2 ? 'primary' : 'default'" @click="lieshiOption = 2">2. 弃置所有【闪】</el-button>
            <el-button :type="lieshiOption === 3 ? 'primary' : 'default'" @click="lieshiOption = 3">3. 弃置所有【杀】</el-button>
          </div>
        </div>
        <div class="star-sub">选择另一名角色：</div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button v-for="p in lieshiAllTargets" :key="'ls-' + p.seat" size="small"
                       :type="lieshiTarget === p.seat ? 'primary' : 'default'"
                       @click="lieshiTarget = p.seat">{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="lieshiTarget == null" @click="doLieshi">发动烈誓</el-button>
          <el-button @click="closeLieshi">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 族荀采【烈誓】：被指定角色选择另一项 -->
    <div v-if="isLieshiOtherMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【烈誓】选择另一项</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button v-for="o in (pending.options || [])" :key="'lo-' + o" type="primary"
                     @click="doLieshiOther(o)">
            {{ o === 1 ? '废除判定区并受 1 点火焰伤害' : o === 2 ? '弃置所有【闪】' : '弃置所有【杀】' }}
          </el-button>
        </div>
      </div>
    </div>

    <!-- 族荀采【蹈节】：失去体力 / 锁定技，交付同族角色 -->
    <div v-if="isDaojieMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【蹈节】选择失去体力或锁定技</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button :type="daojieLoseSkill == null ? 'primary' : 'default'"
                       @click="daojieLoseSkill = null">失去 1 点体力</el-button>
            <el-button v-for="sk in (pending.skillOptions || [])" :key="'dj-sk-' + sk"
                       :type="daojieLoseSkill === sk ? 'primary' : 'default'"
                       @click="daojieLoseSkill = sk">失去锁定技 {{ sk }}</el-button>
          </div>
        </div>
        <div class="star-sub">选择同族角色获得此牌：</div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button v-for="s in (pending.seatOptions || [])" :key="'dj-t-' + s" size="small"
                       :type="daojieTarget === s ? 'primary' : 'default'"
                       @click="daojieTarget = s">
              {{ (state.players.find(p => p.seat === s) || {}).name || ('座位' + s) }}
            </el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="daojieTarget == null" @click="doDaojie">发动蹈节</el-button>
        </div>
      </div>
    </div>

    <!-- 族钟琰【观骨】：发动前选择阴阳 / 目标 / 观看张数（1~4） -->
    <div v-if="guanguStartMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【观骨】{{ me?.guanguYang ? '阳' : '阴' }}</div>
        <div class="star-sub" v-if="me?.guanguYang">
          选择观看牌堆顶的张数（1~4 张），然后选择其中一张获得并使用。
        </div>
        <div class="star-sub" v-else>选择一名角色与观看其手牌的张数（1~4 张，按手牌数封顶），然后选择其中一张获得并使用。</div>
        <div class="star-section" v-if="!me?.guanguYang">
          <div class="tuxi-seats">
            <el-button v-for="p in guanguTargets" :key="'gg-' + p.seat" size="small"
                       :type="guanguTarget === p.seat ? 'primary' : 'default'"
                       @click="pickGuanguTarget(p.seat)">{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-section">
          <div class="tuxi-seats">
            <span class="guangu-count-label">观看张数</span>
            <el-button v-for="n in 4" :key="'gg-n-' + n" size="small"
                       :type="guanguCount === n ? 'primary' : 'default'"
                       :disabled="n > guanguCountMax"
                       @click="guanguCount = n">{{ n }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!me?.guanguYang && guanguTarget == null"
                     @click="doGuangu">发动观骨</el-button>
          <el-button @click="closeGuangu">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 族钟琰【观骨】：选择观看牌 -->
    <div v-if="isGuanguChooseMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【观骨】选择一张牌获得</div>
        <div class="star-sub">{{ pending.prompt }}（选中的牌进入手牌后可使用）</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard v-for="c in guanguCards" :key="'ggc-' + c.id" :card="c"
                         @click="chooseGuangu(c.id)" />
          </div>
        </div>
        <div class="star-actions">
          <el-button @click="chooseGuangu(null)">放弃选择</el-button>
        </div>
      </div>
    </div>

    <!-- 族荀淑【神君】：选择牌名与目标 -->
    <div v-if="isShenjunMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【神君】选择要转化的牌名</div>
        <div class="star-sub">
          {{ pending.prompt }}（当前神君牌 {{ pending.revealedCards?.length || 0 }} 张）。
          选择【杀】时，这些牌会逐张当【杀】使用，不计入本回合出杀次数。
        </div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard v-for="c in (pending.revealedCards || [])" :key="'sjn-' + c.id" :card="c" />
          </div>
        </div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button v-for="n in (pending.skillOptions || [])" :key="'sjn-n-' + n" size="small"
                       :type="shenjunName === n ? 'primary' : 'default'"
                       @click="shenjunName = n">{{ n }}</el-button>
          </div>
        </div>
        <div class="star-sub">需要目标时选择一名其他角色：</div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button v-for="s in (pending.seatOptions || [])" :key="'sjn-t-' + s" size="small"
                       :type="shenjunTarget === s ? 'primary' : 'default'"
                       @click="shenjunTarget = s">
              {{ (state.players.find(p => p.seat === s) || {}).name || ('座位' + s) }}
            </el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!shenjunReady" @click="doShenjun(true)">发动神君</el-button>
          <el-button @click="doShenjun(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 族钟琰【保族】：同族濒死是否发动 -->
    <div v-if="isBaozuMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【保族】是否发动</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button type="primary" @click="doBaozu(true)">发动保族</el-button>
          <el-button @click="doBaozu(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 族王淩【驳龙】：选择目标 -->
    <div v-if="bolongStartMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【驳龙】选择一名其他角色</div>
        <div class="star-sub">目标选择第 1 项时，你交给其一张牌并视为对其使用雷【杀】；选择第 2 项时，其交给你与你手牌数等量张牌并视为对你使用【酒】。</div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button v-for="p in bolongTargets" :key="'bl-' + p.seat" size="small"
                       :type="bolongTarget === p.seat ? 'primary' : 'default'"
                       @click="bolongTarget = p.seat">{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="bolongTarget == null" @click="doBolongStart">发动驳龙</el-button>
          <el-button @click="closeBolong">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 族王淩【驳龙】：目标选择 -->
    <div v-if="isBolongChoiceMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【驳龙】选择一项</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button type="primary" @click="doBolongChoice(1)">1. 对方交给我一张牌并对我使用雷杀</el-button>
          <el-button type="primary" @click="doBolongChoice(2)">2. 我交给对方与我手牌数等量张牌</el-button>
        </div>
      </div>
    </div>

    <!-- 族王淩【驳龙】：发动者交牌 -->
    <div v-if="isBolongGiveMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【驳龙】交给目标一张牌</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard v-for="c in bolongGiveCards" :key="'blg-' + c.id" :card="c"
                         @click="doBolongGive(c.id)" />
          </div>
        </div>
      </div>
    </div>

    <!-- 族王淩【驳龙】：目标交牌 -->
    <div v-if="isBolongTakeMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【驳龙】交给对方牌</div>
        <div class="star-sub">{{ pending.prompt }}（已选 {{ bolongTakeIds.length }}/{{ pending.need || 0 }} 张）</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard v-for="c in bolongTakeCards" :key="'blt-' + c.id" :card="c"
                         :selected="bolongTakeIds.includes(c.id)"
                         @click="toggleBolongTake(c.id)" />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="doBolongTake">确认交牌</el-button>
        </div>
      </div>
    </div>

    <!-- 势邓艾【屯田】：消耗蓄力点，令至多等量角色获得红桃牌 -->
    <div v-if="shiTuntianMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【屯田】消耗蓄力点</div>
        <div class="star-sub">
          当前蓄力 {{ me.shiCharge }}/{{ me.shiChargeMax }}。
          消耗任意点蓄力点，令至多等量名角色各获得一张红桃牌（牌堆或弃牌堆）。
        </div>
        <div class="star-section">
          <div class="star-label">消耗蓄力点</div>
          <el-input-number v-model="shiTuntianAmount" :min="1" :max="me.shiCharge" size="small" />
        </div>
        <div class="star-section">
          <div class="star-label">获得红桃牌的角色（可以不选，仅触发凿险）</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in shiTuntianAllTargets"
              :key="'stt-' + p.seat"
              size="small"
              :type="shiTuntianTargets.includes(p.seat) ? 'primary' : 'default'"
              @click="toggleShiTuntianTarget(p.seat)"
            >{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="shiTuntianTargets.length > shiTuntianAmount"
                     @click="confirmShiTuntian">确认屯田</el-button>
          <el-button @click="closeShiTuntian">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 张昭张纮【直谏】：装备牌置入其他角色装备区 -->
    <div v-if="zhijianMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【直谏】将装备牌置入其他角色装备区</div>
        <div class="star-sub">选择一张手牌中的装备牌和一名其他角色，然后摸一张牌。</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard
              v-for="c in shiHandEquipments"
              :key="'zj-' + c.id"
              :card="c"
              :selected="zhijianCardId === c.id"
              @click="zhijianCardId = zhijianCardId === c.id ? null : c.id"
            />
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">目标角色</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in zhijianTargets"
              :key="'zjt-' + p.seat"
              size="small"
              :type="zhijianTarget === p.seat ? 'primary' : 'default'"
              @click="zhijianTarget = p.seat"
            >{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="zhijianCardId == null || zhijianTarget == null"
                     @click="confirmZhijian">确认直谏</el-button>
          <el-button @click="zhijianMode = false">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 势邓艾【急袭】：结束阶段弃牌并使用虚拟顺手牵羊 -->
    <div v-if="isShiJixiMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【急袭】弃置当前回合角色一张牌</div>
        <div class="star-sub">
          当前回合角色：{{ shiJixiCurrent?.name || '?' }}。
          弃置其一张牌后，对本回合你使用过牌指定过的角色使用无视距离的【顺手牵羊】。
        </div>
        <div class="star-section">
          <div class="star-label">弃置明牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in shiJixiCostCards"
              :key="'sjc-' + c.id"
              :card="c"
              :selected="shiJixiCostId === c.id"
              @click="chooseShiJixiCost(c.id)"
            />
          </div>
          <el-button v-if="shiJixiCurrent && shiJixiCurrent.handCount > 0" size="small"
                     type="warning" plain @click="chooseRandomShiJixiCost">
            随机弃置其一张手牌
          </el-button>
        </div>
        <div class="star-section">
          <div class="star-label">顺手牵羊目标（可多选）</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in shiJixiTargets"
              :key="'sjt-' + p.seat"
              size="small"
              :type="shiJixiChosen.includes(p.seat) ? 'primary' : 'default'"
              @click="toggleShiJixiTarget(p.seat)"
            >{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary"
                     :disabled="shiJixiCostId == null || !shiJixiChosen.length"
                     @click="confirmShiJixi">发动急袭</el-button>
          <el-button @click="declineShiJixi">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 张昭张纮【固政】：选择返还给当前回合角色的一张弃牌 -->
    <div v-if="isGuzhengMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【固政】回收弃牌阶段的手牌</div>
        <div class="star-sub">
          令【{{ guzhengTarget?.name || '该角色' }}】获得其于此阶段弃置的一张手牌；
          若如此做，你获得其余的牌。
        </div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard
              v-for="c in guzhengCards"
              :key="'gz-' + c.id"
              :card="c"
              :selected="guzhengCardId === c.id"
              @click="guzhengCardId = guzhengCardId === c.id ? null : c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="guzhengCardId == null"
                     @click="confirmGuzheng(guzhengCardId)">令其收回此牌</el-button>
          <el-button @click="declineGuzheng">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 董卓【崩坏】：失去体力或减体力上限 -->
    <div v-if="isBengkuiMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【崩坏】选择一项</div>
        <div class="star-sub">当前有体力值比你小的角色，结束阶段必须选择：</div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseBengkui(1)">失去 1 点体力</el-button>
          <el-button type="warning" @click="chooseBengkui(2)">减 1 点体力上限</el-button>
        </div>
      </div>
    </div>

    <!-- 董卓【暴虐】：是否进行判定 -->
    <div v-if="isBaonueMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【暴虐】是否判定？</div>
        <div class="star-sub">主公技：其他群势力角色造成伤害后，你可以判定，若为黑桃，主公回复 1 点体力。</div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseBaonue(true)">进行判定</el-button>
          <el-button @click="chooseBaonue(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 曹丕【行殇】：是否获得阵亡角色的所有牌 -->
    <div v-if="isXingshangMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【行殇】获得了阵亡角色的牌</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseXingshang(true)">获得这些牌</el-button>
          <el-button @click="chooseXingshang(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 曹丕【放逐】：令一名其他角色摸牌并翻面 -->
    <div v-if="isFangzhuMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【放逐】选择一名其他角色</div>
        <div class="star-sub">
          令其摸 {{ pending.need }} 张牌（你已损失的体力值），然后其翻面（背面朝上，将跳过下一个回合）。
        </div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button
              v-for="p in fangzhuOptions"
              :key="'fz-' + p.seat"
              size="small"
              type="warning"
              @click="chooseFangzhu(p.seat)"
            >{{ p.name }}（{{ p.hp }}/{{ p.maxHp }}）{{ p.flipped ? '·已翻面' : '' }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button @click="chooseFangzhu(null)">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 曹丕【颂威】：是否令主公摸一张牌 -->
    <div v-if="isSongweiMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【颂威】是否令主公摸牌？</div>
        <div class="star-sub">主公技：你的黑色判定牌生效后，可以令主公摸 1 张牌。</div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseSongwei(true)">令主公摸 1 张</el-button>
          <el-button @click="chooseSongwei(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 孙坚【英魂】：准备阶段开始时，令一名其他角色摸 X 弃 1，或摸 1 弃 X -->
    <div v-if="isYinghunMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【英魂】选择一项</div>
        <div class="star-sub">
          你已损失 {{ pending.need }} 点体力（X={{ pending.need }}）：
          1.令一名其他角色摸 {{ pending.need }} 张牌，然后弃置一张牌；
          2.令一名其他角色摸一张牌，然后弃置 {{ pending.need }} 张牌。
        </div>
        <div class="star-section">
          <div class="star-label">第一步：选择选项</div>
          <div class="star-actions">
            <el-button
              :type="yinghunMode === 1 ? 'primary' : ''"
              size="small"
              @click="yinghunMode = 1"
            >选项 1：摸 {{ pending.need }} 弃 1</el-button>
            <el-button
              :type="yinghunMode === 2 ? 'primary' : ''"
              size="small"
              @click="yinghunMode = 2"
            >选项 2：摸 1 弃 {{ pending.need }}</el-button>
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">第二步：选择一名其他角色</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in yinghunOptions"
              :key="'yh-' + p.seat"
              size="small"
              type="warning"
              :disabled="!yinghunMode"
              @click="chooseYinghun(p.seat)"
            >{{ p.name }}（手牌 {{ p.handCount }}）</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button @click="chooseYinghun(null)">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 孟获【再起】：是否放弃摸牌，亮出 X 张牌回血 -->
    <div v-if="isZaiqiMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【再起】是否发动？</div>
        <div class="star-sub">
          摸牌阶段开始时，若你已受伤，可以放弃摸牌：从牌堆顶亮出 X 张牌（X 为你已损失的体力值），
          回复等同于其中红桃牌数量的体力，红桃牌置入弃牌堆，其余牌收进手牌。
        </div>
        <div class="luoyi-note">已损失 {{ pending.need }} 点体力 · 将亮出 {{ pending.need }} 张牌</div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseZaiqi(true)">发动再起（亮 {{ pending.need }} 张）</el-button>
          <el-button @click="chooseZaiqi(false)">不发动（正常摸 2 张）</el-button>
        </div>
      </div>
    </div>

    <!-- 庞德【鞬出】：弃置目标一张牌 -->
    <div v-if="isJianduMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【鞬出】弃置【{{ jianduTargetName }}】一张牌</div>
        <div class="star-sub">
          弃置装备牌：此【杀】不可被【闪】响应；弃置手牌：该角色获得此【杀】。
          手牌不可见，只能随机弃置一张。
        </div>
        <div class="star-section">
          <div class="star-label">装备区</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in jianduEquips"
              :key="'jd-' + c.id"
              :card="c"
              :selected="false"
              @click="chooseJiandu(c.id)"
            />
            <span v-if="!jianduEquips.length" class="star-label">无装备</span>
          </div>
        </div>
        <div class="star-actions">
          <el-button v-if="pending.need > 0" type="warning" @click="chooseJiandu(-1)">
            随机弃置一张手牌（{{ pending.need }} 张）
          </el-button>
          <el-button @click="chooseJiandu(null)">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 贾诩【乱武】：对距离最近的角色使用一张【杀】，否则失去 1 点体力 -->
    <div v-if="isLuanwuMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【乱武】</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-label">选择一张【杀】</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in luanwuCards"
              :key="'lw-' + c.id"
              :card="c"
              :selected="luanwuCard === c.id"
              @click="luanwuCard = c.id"
            />
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">选择目标（与你的距离最近）</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in luanwuTargets"
              :key="'lwt-' + p.seat"
              size="small"
              type="warning"
              :disabled="!luanwuCard"
              @click="chooseLuanwu(p.seat)"
            >{{ p.name }}（{{ p.hp }}/{{ p.maxHp }}）</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseLuanwu(null)">不出【杀】，失去 1 点体力</el-button>
        </div>
      </div>
    </div>

    <!-- 庞统【连环】：重铸或当铁索连环使用 -->
    <div v-if="lianhuanMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【连环】</div>
        <div class="star-sub">选择一张梅花手牌：可以重铸摸一张，或当【铁索连环】使用。</div>
        <div class="star-section">
          <div class="star-label">选择梅花手牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand.filter(x => x.suit === '♣')"
              :key="'lh-' + c.id"
              :card="c"
              :selected="lianhuanCard === c.id"
              @click="lianhuanCard = c.id"
            />
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">选择至多两名角色（不选则重铸）</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in (state.players || []).filter(x => x.alive)"
              :key="'lht-' + p.seat"
              size="small"
              :type="lianhuanTargets.includes(p.seat) ? 'primary' : 'default'"
              @click="toggleLianhuanTarget(p.seat)"
            >{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!lianhuanReady" @click="confirmLianhuan(true)">当铁索使用</el-button>
          <el-button :disabled="!lianhuanReady" @click="confirmLianhuan(false)">重铸摸一张</el-button>
          <el-button @click="cancelLianhuan">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 张辽【突袭】：摸牌阶段开始时选择 1-2 名角色 -->
    <div v-if="isTuxiMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【突袭】选择一至两名角色</div>
        <div class="star-sub">
          放弃本次摸牌，随机获得所选角色各一张手牌（只能选有手牌的其他角色）；
          不选则正常摸 2 张。
        </div>
        <div class="star-section">
          <div class="star-label">已选 {{ tuxiTargets.length }} / 最多 2 名</div>
          <div class="tuxi-seats">
            <el-button
              v-for="s2 in tuxiSeats"
              :key="'tx-' + s2.seat"
              size="small"
              :type="tuxiTargets.includes(s2.seat) ? 'primary' : 'default'"
              @click="toggleTuxi(s2.seat)"
            >
              {{ s2.name }}（{{ s2.handCount }} 张）
            </el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="tuxiTargets.length === 0" @click="confirmTuxi">
            发动突袭
          </el-button>
          <el-button @click="skipTuxi">放弃（正常摸 2 张）</el-button>
        </div>
      </div>
    </div>

    <!-- 陆逊【连营】：失去最后的手牌后询问是否摸一张 -->
    <div v-if="isLianyingMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【连营】是否摸一张牌？</div>
        <div class="star-sub">
          你失去了最后的手牌：可以摸一张牌。
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseLianying(true)">摸一张牌</el-button>
          <el-button @click="chooseLianying(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 诸葛亮【观星】：调整牌堆顶 X 张牌的顺序 -->
    <div v-if="isGuanxingMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【观星】调整牌堆顶的牌</div>
        <div class="star-sub">
          共 {{ guanxingAll.length }} 张：上面的是牌堆顶（从上到下依次摸到），
          点「置底」把牌放到牌堆最下面。
        </div>
        <div class="star-section">
          <div class="star-label">牌堆顶（从上到下）</div>
          <div class="guanxing-list">
            <div v-for="(c, i) in guanxingTopCards" :key="'gx-t-' + c.id" class="guanxing-row">
              <span class="gx-idx">{{ i + 1 }}</span>
              <span class="gx-card" :class="{ red: c.red }">{{ c.suit }}{{ c.point }} {{ c.typeCn }}</span>
              <el-button size="small" :disabled="i === 0" @click="moveGuanxingTop(i, -1)">上移</el-button>
              <el-button size="small" :disabled="i === guanxingTopCards.length - 1"
                         @click="moveGuanxingTop(i, 1)">下移</el-button>
              <el-button size="small" @click="toGuanxingBottom(c.id)">置底</el-button>
            </div>
            <div v-if="!guanxingTopCards.length" class="no-hand">牌堆顶没有牌</div>
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">牌堆底（先放的在上，依次往下）</div>
          <div class="guanxing-list">
            <div v-for="c in guanxingBottomCards" :key="'gx-b-' + c.id" class="guanxing-row">
              <span class="gx-card" :class="{ red: c.red }">{{ c.suit }}{{ c.point }} {{ c.typeCn }}</span>
              <el-button size="small" @click="toGuanxingTop(c.id)">放回牌堆顶</el-button>
            </div>
            <div v-if="!guanxingBottomCards.length" class="no-hand">没有牌置于牌堆底</div>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="confirmGuanxing">确定顺序</el-button>
        </div>
      </div>
    </div>

    <!-- 小乔【天香】第一步：弃红桃手牌 + 选转移目标 -->
    <div v-if="isTianxiangMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【天香】转移这次伤害</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-label">选择一张红桃手牌（红颜下黑桃也视为红桃，点面板或底部手牌都行）</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in tianxiangCards"
              :key="'tx-' + c.id"
              :card="c"
              :selected="tianxiangCard === c.id"
              @click="tianxiangCard = c.id"
            />
          </div>
          <div v-if="!tianxiangCards.length" class="no-hand">手里没有红桃牌</div>
        </div>
        <div class="star-section">
          <div class="star-label">把这次伤害转移给</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p2 in tianxiangSeats"
              :key="'tx-s-' + p2.seat"
              size="small"
              :type="tianxiangTarget === p2.seat ? 'primary' : 'default'"
              @click="tianxiangTarget = p2.seat"
            >{{ p2.name }}（{{ p2.general }} {{ p2.hp }} 血）</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="tianxiangCard === null || tianxiangTarget === null"
                     @click="confirmTianxiang">天香</el-button>
          <el-button @click="skipTianxiang">不发动（照常受伤）</el-button>
        </div>
      </div>
    </div>

    <!-- 小乔【天香】第二步：二选一 -->
    <div v-if="isTianxiangChoiceMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【天香】二选一</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseTianxiangOption(1)">选项一：受 1 点伤害后摸牌</el-button>
          <el-button @click="chooseTianxiangOption(2)">选项二：失去 1 点体力并获得该牌</el-button>
        </div>
      </div>
    </div>

    <!-- 张绣【从谏】：交给另一名目标角色一张牌 -->
    <div v-if="isCongjianMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【从谏】交给一名其他目标一张牌</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-label">选择要交出的牌（手牌或装备）</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in congjianCards"
              :key="'cj-' + c.id"
              :card="c"
              :selected="congjianCard === c.id"
              @click="congjianCard = c.id"
            />
          </div>
          <div v-if="!congjianCards.length" class="no-hand">没有可交出的牌</div>
        </div>
        <div class="star-section">
          <div class="star-label">交给哪名其他目标角色</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p2 in congjianTargets"
              :key="'cj-s-' + p2.seat"
              size="small"
              :type="congjianTarget === p2.seat ? 'primary' : 'default'"
              @click="congjianTarget = p2.seat"
            >{{ p2.name }}（{{ p2.general }} {{ p2.hp }} 血）</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="congjianCard === null || congjianTarget === null"
                     @click="confirmCongjian">交给</el-button>
          <el-button @click="skipCongjian">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 界·魏延【狂骨】：回复体力或摸牌 -->
    <div v-if="isKuangguMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【狂骨】选择一项</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!(pending.options || []).includes(1)"
                     @click="chooseKuanggu(1)">回复 1 点体力</el-button>
          <el-button :type="(pending.options || []).includes(2) ? 'primary' : 'default'"
                     :disabled="!(pending.options || []).includes(2)"
                     @click="chooseKuanggu(2)">摸一张牌</el-button>
        </div>
      </div>
    </div>

    <!-- 界·魏延【奇谋】：选择失去的体力 X -->
    <div v-if="qimouMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【奇谋】选择失去的体力 X</div>
        <div class="star-sub">
          本回合计算与其他角色的距离 -X，且可以多使用 X 张【杀】。体力降到 0 会进入濒死。
        </div>
        <div class="star-actions qimou-actions">
          <el-button
            v-for="x in qimouOptions"
            :key="'qm-' + x"
            :type="x === 1 ? 'primary' : 'default'"
            @click="doQimou(x)"
          >失去 {{ x }} 点体力</el-button>
        </div>
        <div class="star-actions">
          <el-button @click="cancelQimou">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 大乔【流离】：弃一张牌把【杀】转移给攻击范围内的其他角色 -->
    <div v-if="isLiuliMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【流离】转移这张【杀】</div>
        <div class="star-sub">
          {{ pending.prompt }}。弃置的牌会进入弃牌堆。
        </div>
        <div class="star-section">
          <div class="star-label">选择要弃置的牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in liuliCards"
              :key="'ll-' + c.id"
              :card="c"
              :selected="liuliCard === c.id"
              @click="liuliCard = c.id"
            />
          </div>
          <div v-if="!liuliCards.length" class="no-hand">没有可弃置的牌</div>
        </div>
        <div class="star-section">
          <div class="star-label">把【杀】转移给（攻击范围内）</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p2 in liuliSeats"
              :key="'ll-s-' + p2.seat"
              size="small"
              :type="liuliTarget === p2.seat ? 'primary' : 'default'"
              @click="liuliTarget = p2.seat"
            >{{ p2.name }}（{{ p2.general }} {{ p2.hp }} 血）</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="liuliCard === null || liuliTarget === null"
                     @click="confirmLiuli">流离</el-button>
          <el-button @click="skipLiuli">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 张角【鬼道】/ 司马懿【鬼才】：打出一张牌替换判定牌 -->
    <div v-if="isGuidaoMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">{{ guidaoIsGuicai ? '【鬼才】替换判定牌' : '【鬼道】替换判定牌' }}</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-label">
            {{ guidaoIsGuicai ? '选一张手牌代替判定牌，原判定牌会被弃置'
                : '选一张黑色手牌打出，原判定牌会被弃置' }}
          </div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in guidaoCards"
              :key="'gd-' + c.id"
              :card="c"
              :selected="guidaoCard === c.id"
              @click="guidaoCard = c.id"
            />
          </div>
          <div v-if="!guidaoCards.length" class="no-hand">手里没有黑色牌</div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!guidaoCard" @click="confirmGuidao">打出替换</el-button>
          <el-button @click="skipGuidao">不替换</el-button>
        </div>
      </div>
    </div>

    <!-- 张角【雷击】：选择一名其他角色判定 -->
    <div v-if="isLeijiMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【雷击】令一名其他角色判定</div>
        <div class="star-sub">
          你使用 / 打出了【闪】：黑桃则你对其造成 2 点雷电伤害；
          梅花则你回复 1 点体力，然后对其造成 1 点雷电伤害。
        </div>
        <div class="star-section">
          <div class="star-label">选择判定目标</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p2 in leijiSeats"
              :key="'lj-' + p2.seat"
              size="small"
              :type="leijiTarget === p2.seat ? 'primary' : 'default'"
              @click="leijiTarget = p2.seat"
            >{{ p2.name }}（{{ p2.general }} {{ p2.hp }} 血）</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="leijiTarget === null" @click="confirmLeiji">发动雷击</el-button>
          <el-button @click="skipLeiji">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 周瑜【反间】：目标选择一种花色 -->
    <div v-if="isFanjianSuitMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【反间】请选择一种花色</div>
        <div class="star-sub">
          【{{ seatName(pending.sourceSeat) }}】令你选择一种花色：你获得其一张手牌并展示，
          若此牌的花色与你所选不同，你受到 1 点伤害。
        </div>
        <div class="star-actions">
          <el-button
            v-for="s2 in SUITS"
            :key="'fj-' + s2.key"
            :type="fjSuit === s2.key ? 'primary' : 'default'"
            @click="fjSuit = s2.key"
          >{{ s2.cn }}{{ s2.icon }}</el-button>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!fjSuit" @click="confirmFanjianSuit">确定花色</el-button>
        </div>
      </div>
    </div>

    <!-- 张角【黄天】：群势力角色把一张【闪】/【闪电】交给张角 -->
    <div v-if="huangtianMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【黄天】把牌交给张角</div>
        <div class="star-sub">
          你是群势力角色，出牌阶段限一次：可以把一张【闪】或【闪电】交给主公【{{ seatName(state.huangtianSeat) }}】。
        </div>
        <div class="star-section">
          <div class="star-label">选择要交出的牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in huangtianCards"
              :key="'ht-' + c.id"
              :card="c"
              :selected="huangtianCard === c.id"
              @click="huangtianCard = c.id"
            />
          </div>
          <div v-if="!huangtianCards.length" class="no-hand">手里没有【闪】或【闪电】</div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!huangtianCard" @click="confirmHuangtian">交给张角</el-button>
          <el-button @click="cancelHuangtian">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 夏侯惇【刚烈】：受伤后询问是否判定 -->
    <div v-if="isGanglieMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【刚烈】是否判定？</div>
        <div class="star-sub">
          你受到【{{ ganglieSourceName }}】的伤害：可以进行一次判定，
          若结果不为红桃，其须选择「弃置两张手牌」或「受到你造成的 1 点伤害」。
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseGanglie(true)">判定</el-button>
          <el-button @click="chooseGanglie(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 夏侯惇【刚烈】：伤害来源二选一 -->
    <div v-if="isGanglieChoiceMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【刚烈】请选择一项</div>
        <div class="star-sub">
          【{{ ganglieTargetName }}】的刚烈判定不为红桃，你需要选择：
          弃置两张手牌，或受到其造成的 1 点伤害{{ ganglieCanDiscard ? '' : '（手牌不足两张，只能选第二项）' }}。
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!ganglieCanDiscard" @click="chooseGanglieChoice(1)">
            弃置两张手牌
          </el-button>
          <el-button :type="ganglieCanDiscard ? 'default' : 'primary'" @click="chooseGanglieChoice(2)">
            受到 1 点伤害
          </el-button>
        </div>
      </div>
    </div>

    <!-- 神·华佗【滤心】：交出牌后二选一 -->
    <div v-if="isLvxinChoiceMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【滤心】请选择一项</div>
        <div class="star-sub">
          {{ pending.prompt }}。目标当前手牌 {{ lvxinTargetHand }} 张；
          若其因此摸到 / 弃置了与你交出牌同名的牌，其下次发动技能时回复 / 失去 1 点体力。
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseLvxinOption(1)">令其摸 {{ pending.need }} 张牌</el-button>
          <el-button @click="chooseLvxinOption(2)">令其随机弃 {{ pending.need }} 张手牌</el-button>
        </div>
      </div>
    </div>

    <!-- 华雄【耀武】：红色【杀】造成伤害后，伤害来源二选一 -->
    <div v-if="isYaowuMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【耀武】请选择一项</div>
        <div class="star-sub">
          {{ pending.prompt }}{{ yaowuCanHeal ? '' : '（你未受伤，只能摸牌）' }}
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!yaowuCanHeal" @click="chooseYaowu(1)">
            回复 1 点体力
          </el-button>
          <el-button :type="yaowuCanHeal ? 'default' : 'primary'" @click="chooseYaowu(2)">
            摸 1 张牌
          </el-button>
        </div>
      </div>
    </div>

    <!-- 开局换牌：保留初始手牌或重发等量随机牌 -->
    <div v-if="isMulliganMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">开局换牌</div>
        <div class="star-sub">
          是否保留当前 {{ pending?.need || (state?.hand || []).length }} 张初始手牌？
          选择换牌后，当前手牌会洗回牌堆（不进弃牌堆），并重新随机获得等量手牌。
        </div>
        <div class="star-section">
          <div class="star-label">你的初始手牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'mg-' + c.id"
              :card="c"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseMulligan(false)">保留手牌</el-button>
          <el-button @click="chooseMulligan(true)">重新换牌</el-button>
        </div>
      </div>
    </div>

    <!-- 斗地主：叫分抢地主 -->
    <div v-if="isBidMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">叫分抢地主</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-label">你的手牌</div>
          <div class="star-cards">
            <PlayingCard v-for="c in state.hand" :key="'bid-' + c.id" :card="c" />
          </div>
        </div>
        <div class="star-actions">
          <el-button
            v-for="s in bidOptions"
            :key="'bido-' + s"
            :type="s === 0 ? 'default' : 'primary'"
            @click="chooseBid(s)"
          >{{ s === 0 ? '不叫' : s + ' 分' }}</el-button>
        </div>
      </div>
    </div>

    <!-- 斗地主：农民阵亡后的存活农民奖励 -->
    <div v-if="isFarmerRewardMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【斗地主】农民阵亡</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-actions">
          <el-button type="primary" @click="doFarmerReward(true)">摸两张牌</el-button>
          <el-button type="success" @click="doFarmerReward(false)">回复 1 点体力</el-button>
        </div>
      </div>
    </div>

    <!-- 夏侯渊【神速】：回合开始选择至多三项 -->
    <div v-if="isShensuMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【神速】选择至多三项</div>
        <div class="star-sub">
          每选择一项，视为你使用一张无距离限制的【杀】。第 2 项需要弃置一张装备牌；
          第 3 项会跳过弃牌阶段并翻面。
        </div>
        <div class="star-section">
          <div class="opt-list">
            <button
              type="button"
              class="opt-btn"
              :class="{ on: shensuChoices.includes(1) }"
              @click="toggleShensuChoice(1)"
            >
              1. 跳过判定阶段和摸牌阶段
            </button>
            <button
              type="button"
              class="opt-btn"
              :class="{ on: shensuChoices.includes(2) }"
              :disabled="!shensuEquipOptions.length"
              @click="toggleShensuChoice(2)"
            >
              2. 跳过出牌阶段并弃置一张装备牌
              <span v-if="!shensuEquipOptions.length" class="opt-note">（没有装备牌）</span>
            </button>
            <button
              type="button"
              class="opt-btn"
              :class="{ on: shensuChoices.includes(3) }"
              @click="toggleShensuChoice(3)"
            >
              3. 跳过弃牌阶段并翻面
            </button>
          </div>
        </div>
        <div v-if="shensuChoices.includes(2)" class="star-section">
          <div class="star-label">选择第 2 项要弃置的装备牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in shensuEquipOptions"
              :key="'ss-eq-' + c.id"
              :card="c"
              :selected="shensuEquipId === c.id"
              @click="shensuEquipId = c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!shensuCanConfirm" @click="confirmShensu">
            发动神速（{{ shensuChoices.length }} 项）
          </el-button>
          <el-button @click="skipShensu">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 夏侯渊【神速】：为虚拟【杀】选择目标 -->
    <div v-if="isShensuTargetMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【神速】选择【杀】的目标</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button
              v-for="p in shensuTargetPlayers"
              :key="'ss-t-' + p.seat"
              size="small"
              :type="shensuTargetSeat === p.seat ? 'primary' : 'default'"
              @click="shensuTargetSeat = p.seat"
            >
              {{ p.name }}（手牌 {{ p.handCount }}）
            </el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="shensuTargetSeat == null" @click="chooseShensuTarget">
            视为使用【杀】
          </el-button>
        </div>
      </div>
    </div>

    <!-- 曹仁【据守】：是否发动 -->
    <div v-if="isJushouMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【据守】是否发动</div>
        <div class="star-sub">
          翻面（背面朝上），若如此做，摸四张牌，然后选择一项：弃置一张不为装备牌的牌，
          或使用一张装备牌。背面朝上的角色下回合开始时会翻回正面并跳过该回合。
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseJushou(true)">发动据守</el-button>
          <el-button @click="chooseJushou(false)">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 曹仁【据守】：弃非装备牌 / 使用装备牌 -->
    <div v-if="isJushouChoiceMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【据守】选择一项</div>
        <div class="star-sub">先选择方案，再点一张对应的手牌。</div>
        <div class="star-section">
          <div class="opt-list">
            <button
              type="button"
              class="opt-btn"
              :class="{ on: jushouOption === 1 }"
              :disabled="!jushouNonEquipCards.length"
              @click="selectJushouOption(1)"
            >
              1. 弃置一张不为装备牌的牌
              <span v-if="!jushouNonEquipCards.length" class="opt-note">（没有非装备牌）</span>
            </button>
            <button
              type="button"
              class="opt-btn"
              :class="{ on: jushouOption === 2 }"
              :disabled="!jushouEquipCards.length"
              @click="selectJushouOption(2)"
            >
              2. 使用一张装备牌
              <span v-if="!jushouEquipCards.length" class="opt-note">（没有装备牌）</span>
            </button>
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">
            {{ jushouOption === 1 ? '选择要弃置的非装备牌' : '选择要使用的装备牌' }}
          </div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in (jushouOption === 1 ? jushouNonEquipCards : jushouEquipCards)"
              :key="'js-' + c.id"
              :card="c"
              :selected="jushouCardId === c.id"
              @click="jushouCardId = c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!jushouCardId" @click="confirmJushouChoice">
            确认
          </el-button>
        </div>
      </div>
    </div>

    <!-- 鲁肃【好施】：是否多摸两张 -->
    <div v-if="isHaoshiMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【好施】是否多摸两张？</div>
        <div class="star-sub">
          多摸两张牌；若摸牌后手牌数大于 5，需要将一半（向下取整）的手牌交给一名手牌最少的其他角色。
        </div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseHaoshi(true)">多摸两张</el-button>
          <el-button @click="chooseHaoshi(false)">正常摸牌</el-button>
        </div>
      </div>
    </div>

    <!-- 鲁肃【好施】：交出一半手牌 -->
    <div v-if="isHaoshiGiveMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【好施】交出 {{ pending.need }} 张手牌</div>
        <div class="star-sub">选择 {{ pending.need }} 张手牌，交给一名手牌最少的其他角色。</div>
        <div class="star-section">
          <div class="star-label">选择手牌（{{ haoshiGiveIds.length }}/{{ pending.need }}）</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in haoshiGiveCards"
              :key="'hsg-' + c.id"
              :card="c"
              :selected="haoshiGiveIds.includes(c.id)"
              @click="toggleHaoshiGive(c.id)"
            />
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">交给</div>
          <div class="tuxi-seats">
            <el-button
              v-for="s in (pending.seatOptions || [])"
              :key="'hsg-t-' + s"
              size="small"
              :type="haoshiGiveTarget === s ? 'primary' : 'default'"
              @click="haoshiGiveTarget = s"
            >{{ seatName(s) }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary"
                     :disabled="haoshiGiveIds.length !== pending.need || haoshiGiveTarget == null"
                     @click="confirmHaoshiGive">确认交出</el-button>
        </div>
      </div>
    </div>

    <!-- 鲁肃【缔盟】：弃 X 张牌 -->
    <div v-if="isDimengMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【缔盟】弃置 {{ pending.need }} 张手牌</div>
        <div class="star-sub">
          【{{ seatName(pending.options?.[0]) }}】与【{{ seatName(pending.options?.[1]) }}】手牌数相差
          {{ pending.need }}；弃置等量手牌后，两人交换手牌。
        </div>
        <div class="star-section">
          <div class="star-label">选择手牌（{{ dimengIds.length }}/{{ pending.need }}）</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'dm-' + c.id"
              :card="c"
              :selected="dimengIds.includes(c.id)"
              @click="toggleDimengCard(c.id)"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="dimengIds.length !== pending.need"
                     @click="confirmDimeng">确认弃牌</el-button>
        </div>
      </div>
    </div>

    <!-- 张郃【巧变】：弃一张手牌跳过当前阶段 -->
    <div v-if="isQiaobianMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【巧变】跳过{{ state.phaseCn }}阶段</div>
        <div class="star-sub">{{ pending.prompt }}</div>
        <div class="star-section">
          <div class="star-label">选择 1 张手牌弃置</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'qb-' + c.id"
              :card="c"
              :selected="qiaobianCardId === c.id"
              @click="qiaobianCardId = qiaobianCardId === c.id ? null : c.id"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="danger" :disabled="qiaobianCardId == null"
                     @click="confirmQiaobian">发动巧变</el-button>
          <el-button @click="declineQiaobian">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 张郃【巧变】：跳过摸牌后拿牌 -->
    <div v-if="isQiaobianTakeMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【巧变】获得一至两名角色各一张手牌</div>
        <div class="star-sub">选择一至两名有手牌的其他角色（随机获得其一张手牌），也可以放弃。</div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button
              v-for="s in (pending.options || [])"
              :key="'qbt-' + s"
              size="small"
              :type="qiaobianTakeSeats.includes(s) ? 'primary' : 'default'"
              @click="toggleQiaobianTake(s)"
            >{{ seatName(s) }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="qiaobianTakeSeats.length === 0"
                     @click="confirmQiaobianTake">确认</el-button>
          <el-button @click="skipQiaobianTake">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 张郃【巧变】：跳过出牌后移牌 -->
    <div v-if="isQiaobianMoveMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【巧变】移动场上的一张牌</div>
        <div class="star-sub">选择一张判定区 / 装备区的牌和一名目标角色，将该牌移到其对应空区域；也可以放弃。</div>
        <div class="star-section">
          <div class="star-cards">
            <div v-for="f in qiaobianFieldCards" :key="'qbf-' + f.card.id" class="field-card-pick">
              <PlayingCard
                :card="f.card"
                :selected="qiaobianMoveCardId === f.card.id"
                @click="selectQiaobianMove(f)"
              />
              <span class="field-owner">{{ f.ownerName }}</span>
            </div>
          </div>
        </div>
        <div v-if="qiaobianSelectedMove" class="star-section">
          <div class="star-label">移动到</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in qiaobianMoveTargets"
              :key="'qbm-' + p.seat"
              size="small"
              :type="qiaobianMoveTarget === p.seat ? 'primary' : 'default'"
              @click="qiaobianMoveTarget = p.seat"
            >{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!qiaobianMoveReady" @click="confirmQiaobianMove">
            确认移动
          </el-button>
          <el-button @click="skipQiaobianMove">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 邓艾【屯田】：是否判定 -->
    <div v-if="isTuntianMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【屯田】是否判定？</div>
        <div class="star-sub">非红桃的判定牌将置于你的武将牌上成为【田】，你与其他角色的距离 -【田】数。</div>
        <div class="star-actions">
          <el-button type="danger" @click="chooseTuntian(true)">判定</el-button>
          <el-button @click="chooseTuntian(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 邓艾【急袭】：一张【田】当【顺手牵羊】 -->
    <div v-if="jixiMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【急袭】选择一张【田】</div>
        <div class="star-sub">将一张【田】当【顺手牵羊】使用（距离 1 以内），选择目标后确认。</div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard
              v-for="c in (me.tian || [])"
              :key="'jx-' + c.id"
              :card="c"
              :selected="jixiCardId === c.id"
              @click="jixiCardId = jixiCardId === c.id ? null : c.id"
            />
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">目标</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in jixiTargets"
              :key="'jxt-' + p.seat"
              size="small"
              :type="jixiTarget === p.seat ? 'primary' : 'default'"
              @click="jixiTarget = p.seat"
            >{{ p.name }}</el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!jixiCardId || jixiTarget == null"
                     @click="confirmJixi">发动急袭</el-button>
          <el-button @click="jixiMode = false">取消</el-button>
        </div>
      </div>
    </div>

    <!-- 曹仁【解围】：弃一张牌并移动场上的一张牌 -->
    <div v-if="isJieweiMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【解围】弃一张牌，移动场上一张牌</div>
        <div class="star-sub">
          你从背面翻至正面：可以先弃一张自己的牌，然后把场上的一张装备牌 / 判定牌
          移动到一名其他角色的对应空区域；也可以直接放弃。
        </div>
        <div class="star-section">
          <div class="star-label">1. 弃置一张牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in jieweiDiscardCards"
              :key="'jw-d-' + c.id"
              :card="c"
              :selected="jieweiDiscardId === c.id"
              @click="selectJieweiDiscard(c)"
            />
          </div>
        </div>
        <div class="star-section">
          <div class="star-label">2. 选择要移动的场上牌</div>
          <div class="star-cards">
            <div v-for="f in jieweiFieldCards" :key="'jw-f-' + f.card.id" class="field-card-pick">
              <PlayingCard
                :card="f.card"
                :selected="jieweiMoveCardId === f.card.id"
                @click="selectJieweiMove(f)"
              />
              <span class="field-owner">{{ f.ownerName }}</span>
            </div>
          </div>
        </div>
        <div v-if="jieweiSelectedMove" class="star-section">
          <div class="star-label">3. 移动到</div>
          <div class="tuxi-seats">
            <el-button
              v-for="p in jieweiTargetPlayers"
              :key="'jw-t-' + p.seat"
              size="small"
              :type="jieweiTargetSeat === p.seat ? 'primary' : 'default'"
              @click="jieweiTargetSeat = p.seat"
            >
              {{ p.name }}
            </el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="!jieweiReady" @click="confirmJiewei">
            发动解围
          </el-button>
          <el-button @click="skipJiewei">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 界·徐盛【破军】：选择扣置目标的牌 -->
    <div v-if="isPojunMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【破军】选择扣置的牌</div>
        <div class="star-sub">
          可将【{{ pojunTargetName }}】至多 {{ pending.maxNeed }} 张牌扣置于其武将牌旁
          （X 为其体力值 {{ pojunTargetHp }}）；当前回合结束后，其获得这些牌。
          手牌背面不公开，装备牌可点选。
        </div>
        <div class="star-section" v-if="pojunHandIds.length">
          <div class="star-label">手牌（{{ pojunHandIds.length }} 张，背面朝上）</div>
          <div class="star-cards">
            <button
              v-for="(id, i) in pojunHandIds"
              :key="'pj-h-' + id"
              type="button"
              class="pojun-back"
              :class="{ on: pojunSelected.includes(id) }"
              @click="togglePojunCard(id)"
            >
              <span>手牌</span>
              <small>#{{ i + 1 }}</small>
            </button>
          </div>
        </div>
        <div class="star-section" v-if="pojunEquipCards.length">
          <div class="star-label">装备区</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in pojunEquipCards"
              :key="'pj-e-' + c.id"
              :card="c"
              :selected="pojunSelected.includes(c.id)"
              @click="togglePojunCard(c.id)"
            />
          </div>
        </div>
        <div class="star-sub">
          已选 {{ pojunSelected.length }} / {{ pending.maxNeed }} 张
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="confirmPojun">发动破军</el-button>
          <el-button @click="skipPojun">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 妖·周泰【断脉】：指定一名角色 -->
    <div v-if="isDuanmaiMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【断脉】指定一名角色</div>
        <div class="star-sub">
          令其在下一个回合不能成为【桃】或【桃园结义】的目标。每回合限一次。
        </div>
        <div class="star-section">
          <div class="tuxi-seats">
            <el-button
              v-for="p in duanmaiSeats"
              :key="'dm-' + p.seat"
              size="small"
              :type="duanmaiTargetSeat === p.seat ? 'primary' : 'default'"
              @click="duanmaiTargetSeat = p.seat"
            >
              {{ p.name }}
            </el-button>
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" :disabled="duanmaiTargetSeat == null" @click="confirmDuanmai">
            发动断脉
          </el-button>
          <el-button @click="skipDuanmai">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 周泰【奋激】：是否失去 1 点体力令其摸两张 -->
    <div v-if="isFenjiMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【奋激】是否发动</div>
        <div class="star-sub">{{ pending?.prompt }}</div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseFenji(true)">失去 1 点体力，令其摸两张</el-button>
          <el-button @click="chooseFenji(false)">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 武·陆逊【雄幕】：是否发动 -->
    <div v-if="isXiongmStartMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【雄幕】是否发动</div>
        <div class="star-sub">
          将手牌摸至体力上限（{{ me?.maxHp }} 张），然后可将任意张牌随机置入牌堆，
          从牌堆或弃牌堆获得等量点数为 8 的牌（不计入手牌上限）。
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseXiongmStart(true)">发动雄幕</el-button>
          <el-button @click="chooseXiongmStart(false)">不发动</el-button>
        </div>
      </div>
    </div>

    <!-- 武·陆逊【雄幕】：选择要洗回牌堆的手牌 -->
    <div v-if="isXiongmPutMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【雄幕】选择要随机置入牌堆的牌</div>
        <div class="star-sub">
          已选 {{ xiongmSelected.length }} 张；换回等量点数为 8 的牌，这些牌不计入手牌上限。
          不选则直接跳过。
        </div>
        <div class="star-section">
          <div class="star-label">你的手牌</div>
          <div class="star-cards">
            <PlayingCard
              v-for="c in state.hand"
              :key="'xm-' + c.id"
              :card="c"
              :selected="xiongmSelected.includes(c.id)"
              @click="toggleXiongmCard(c.id)"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="confirmXiongmPut">确认换牌</el-button>
          <el-button @click="skipXiongmPut">跳过</el-button>
        </div>
      </div>
    </div>

    <!-- 神·姜维【九伐】：是否亮出牌堆顶九张 -->
    <div v-if="isJiufaStartMode" class="star-mask">
      <div class="star-panel luoyi-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【九伐】是否发动</div>
        <div class="star-sub">
          你已使用 / 打出 9 个不同牌名。发动后亮出牌堆顶九张牌，
          选择并获得其中点数重复的牌各一张，其余置入弃牌堆。
        </div>
        <div class="star-actions">
          <el-button type="primary" @click="chooseJiufaStart(true)">发动九伐</el-button>
          <el-button @click="chooseJiufaStart(false)">放弃</el-button>
        </div>
      </div>
    </div>

    <!-- 神·姜维【九伐】：选择点数重复的牌 -->
    <div v-if="isJiufaPickMode" class="star-mask">
      <div class="star-panel">
        <OverlayCollapseButton @click="collapseOverlay" />
        <div class="star-title">【九伐】选择一张点数重复的牌</div>
        <div class="star-sub">
          同点数的其余牌会置入弃牌堆；选完后若还有其他重复点数，会继续询问。
        </div>
        <div class="star-section">
          <div class="star-cards">
            <PlayingCard
              v-for="c in jiufaCards"
              :key="'jf-' + c.id"
              :card="c"
              :selected="(pending?.options || []).includes(c.id)"
              :disabled="!(pending?.options || []).includes(c.id)"
              @click="doJiufaPick(c.id)"
            />
          </div>
        </div>
        <div class="star-actions">
          <el-button @click="doJiufaPick(null)">放弃剩余选牌</el-button>
        </div>
      </div>
    </div>

    <!-- 互动道具动画层 -->
    <div class="fx-layer" ref="fxLayer"></div>
    <transition name="fx-fade">
      <div v-if="fxToast" class="fx-toast">{{ fxToast }}</div>
    </transition>
  </div>

  <div v-else class="loading-screen">
    <div class="loading-text">正在进入牌桌……</div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, watch, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PlayerTopCard from '../components/PlayerTopCard.vue'
import GeneralDetail from '../components/GeneralDetail.vue'
import PlayingCard from '../components/PlayingCard.vue'
import OverlayCollapseButton from '../components/OverlayCollapseButton.vue'
import {
  getState, playCard, respondCard, endPlay, discardCards, recastCard, startGame, chooseGeneral,
  unchooseGeneral, sendChat,
  addBot,
  leaveRoom, dissolveRoom, useSkill, interact, pickCard, sendLiang,
  qixingInit, qixingReplace, endPhase, shelie, gongxin, yiji, luoyi, lieren, ganglie, ganglieChoice, tuxi, lianying, setFreeMode,
  guidao, leiji, huangtian, fanjianSuit, guanxing, liuli, tianxiang, tianxiangChoice,
  lvxinChoice, yaowu, mulligan, xiongmStart, xiongmPut, jiufaStart, jiufaPick,
  shensu, shensuTarget, jushou, jushouChoice, jiewei, pojun, duanmai, fenji,
  guhuo, guhuoAsk, quhu, quhuResp, quhuDamage, jieming, nieyu, tianyi, tianyiResp,
  shuangxiong, bengkui, baonue, zhiji, xingshang, fangzhu, songwei,
  yinghun, zaiqi, jiandu, luanwu, bidDizhu, feiyang as feiyangApi,
  haoshi as haoshiApi, haoshiGive as haoshiGiveApi, dimeng as dimengApi,
  qiaobian as qiaobianApi, qiaobianTake as qiaobianTakeApi,
  qiaobianMove as qiaobianMoveApi, tuntian as tuntianApi, jixi as jixiApi,
  xiangle as xiangleApi, fangquan as fangquanApi, fangquanEnd as fangquanEndApi,
  jijiang as jijiangApi, zhibaa as zhibaaApi,
  zhibaaAccept as zhibaaAcceptApi, zhibaaResp as zhibaaRespApi,
  shiTuntian as shiTuntianApi, shiJixi as shiJixiApi,
  zhijian as zhijianApi, guzheng as guzhengApi,
  huashen as huashenApi, xinsheng as xinshengApi, farmerReward as farmerRewardApi, juzhan as juzhanApi,
  sanshao as sanshaoApi, sijun as sijunApi, tianjie as tianjieApi,
  lieshi as lieshiApi, lieshiOther as lieshiOtherApi, daojie as daojieApi,
  guangu as guanguApi, guanguChoose as guanguChooseApi, baozu as baozuApi,
  shenjun as shenjunApi, bolong as bolongApi, bolongChoice as bolongChoiceApi,
  bolongGive as bolongGiveApi, bolongTake as bolongTakeApi,
  congjian, kuanggu,
  surrender as surrenderApi, surrenderVote as surrenderVoteApi,
  surrenderWithdraw as surrenderWithdrawApi,
  reroll as rerollApi, setGeneralPool as setGeneralPoolApi
} from '../api/game'
import { getPlayerId, getSavedName } from '../utils/player'
import { getToken, saveUser } from '../utils/auth'
import { me as fetchMe } from '../api/auth'

const route = useRoute()
const router = useRouter()
const roomId = route.params.roomId
/** 观战：不占座位、不拿手牌、不能操作，只读牌桌 */
const isWatcher = route.name === 'watch'
const playerId = isWatcher ? null : getPlayerId()

const state = ref(null)

// ---------------- 攻击箭头 ----------------
const barRef = ref(null)
const barSize = ref({ w: 0, h: 0 })
/** 座位号 → 卡片相对 .players-bar 的位置 */
const seatRects = ref({})
const arrowGroups = ref([])
let lastArrowId = 0
const arrowTimers = []

/** 量一次所有座位卡片的位置，箭头端点用 */
function measureBar() {
  const el = barRef.value
  if (!el) return
  const base = el.getBoundingClientRect()
  barSize.value = { w: Math.max(1, base.width), h: Math.max(1, base.height) }
  const map = {}
  el.querySelectorAll('[data-seat]').forEach((n) => {
    const r = n.getBoundingClientRect()
    map[Number(n.dataset.seat)] = {
      cx: r.left - base.left + r.width / 2,
      top: r.top - base.top,
      bottom: r.bottom - base.top,
    }
  })
  seatRects.value = map
}
const selectedCard = ref(null)
const selectedTargets = ref([])
const selectedDiscards = ref([])
const pairMode = ref(false)
const pairCards = ref([])
/** 朱雀羽扇：本次把普通【杀】当火【杀】使用 */
const fanMode = ref(false)
/** 响应借刀杀人时：是否用朱雀羽扇把普通【杀】当火【杀】打出 */
const fireRespond = ref(false)
const skillMode = ref(false)
const skillCards = ref([])
const skillTargets = ref([])
const qimouMode = ref(false)
/** 神·诸葛亮【七星】：起始选牌 / 摸牌阶段替换 */
const qixingHand = ref([])
const qixingStars = ref([])
/** 神·吕蒙【涉猎】 / 【攻心】 */
const shelieSelected = ref([])
const gongxinCard = ref(null)
/** 神·诸葛亮结束阶段：正在选择狂风 / 大雾的目标 */
const endSkillMode = ref('')
const endSkillTargets = ref([])
/** 补粮模式：先点一张手牌，再选留给自己还是转移整张宝物 */
const liangMode = ref(false)
const liangCard = ref(null)
const overVisible = ref(false)
/** 战况日志按轮次分组（后端 logs 已带 round/time/text，round=0 为准备阶段） */
const roundGroups = computed(() => {
  const groups = []
  for (const e of state.value?.logs || []) {
    const r = e.round
    let g = groups[groups.length - 1]
    if (!g || g.round !== r) {
      g = { round: r, lines: [] }
      groups.push(g)
    }
    g.lines.push(e)
  }
  return groups
})
/** 本轮轮次（从主公起算，走一圈算一轮） */
const currentRound = computed(() => state.value?.round ?? 0)
/** 中间行动区：本轮记录 */
const currentLines = computed(() => {
  const g = roundGroups.value.find((x) => x.round === currentRound.value)
  return g ? g.lines : []
})
/** 左上历史轮：本轮之前的轮次，最新在前 */
const historyRounds = computed(() =>
  roundGroups.value.filter((x) => x.round < currentRound.value).slice().sort((a, b) => b.round - a.round)
)
/** 历史轮展开状态，默认全部折叠 */
const expandedRounds = ref({})
function toggleRound(round) {
  expandedRounds.value = { ...expandedRounds.value, [round]: !expandedRounds.value[round] }
}
function roundLabel(round) {
  return round >= 1 ? `第 ${round} 轮` : '准备阶段'
}
const actionBox = ref(null)
const currentPlayer = computed(
  () => state.value?.players.find((p) => p.seat === state.value?.currentSeat) || null
)

const SHA_TYPES = ['SHA', 'HUOSHA', 'LEISHA']
const TARGET_TYPES = [...SHA_TYPES, 'JUEDOU', 'GUOHE', 'SHUNSHOU', 'LEIBU', 'BINGLIANG', 'HUOGONG', 'TIEXUO', 'JIEDA']
/** 锦囊牌（含延时锦囊），用于【帷幕】的黑色锦囊判断 */
const TRICK_TYPES = ['NANMAN', 'WANJIAN', 'JUEDOU', 'GUOHE', 'SHUNSHOU', 'LEIBU', 'BINGLIANG', 'HUOGONG', 'TIEXUO', 'JIEDA', 'TAOYUAN', 'WUZHONG']

/** 局内聊天 */
const PRESET_CHATS = [
  '快点儿吧，等到我花儿都谢了！',
  '你这波操作，我看不懂但大受震撼',
  '稳住，我们能赢！',
  '牌不错，可惜马上就是我的了～',
  '主公莫慌，我来护驾！'
]
const presetCollapsed = ref(false)
try {
  presetCollapsed.value = window.localStorage.getItem('sgs-chat-presets-collapsed') === '1'
} catch (e) {
  // 隐私模式 / 本地存储不可用时保持默认展开
}
function togglePresetCollapsed() {
  presetCollapsed.value = !presetCollapsed.value
  try {
    window.localStorage.setItem('sgs-chat-presets-collapsed', presetCollapsed.value ? '1' : '0')
  } catch (e) {
    // 本地存储不可用时只影响当前页面
  }
}
const chatText = ref('')
const chatBox = ref(null)
/** 观战者没有座位，用本地昵称或随机观众名 */
const watcherName = isWatcher ? (getSavedName() || '观众' + Math.random().toString(36).slice(2, 5)) : ''

async function sendChatText(t) {
  try {
    const res = await sendChat(roomId, {
      playerId,
      nickname: isWatcher ? watcherName : undefined,
      text: t
    })
    chatText.value = ''
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function doChat() {
  const t = chatText.value.trim()
  if (!t) return
  await sendChatText(t)
}

/** 快捷语：点击立即发送，省去打字 */
async function sendPreset(text) {
  if (!text) return
  await sendChatText(text)
}

/** 选将 */
function selectCandidate(general) {
  // 所有模式都允许在全部选完前点其他候选改选
  pickedGeneral.value = general
}

async function confirmPick() {
  if (!pickedGeneral.value) return
  await guard(() => chooseGeneral(roomId, { playerId, general: pickedGeneral.value }))
}

async function cancelPick() {
  await guard(async () => {
    const res = await unchooseGeneral(roomId, { playerId })
    pickedGeneral.value = null
    return res
  })
}

/** 主动 / 转化技能的出牌阶段用法 */
const SKILL_RULES = {
  RENDE:   { cards: [1, 99], targets: 1, label: '仁德', hint: '选择任意张手牌交给一名其他角色，给 2 张以上可回血' },
  ZHIENG:  { cards: [1, 99], targets: 0, label: '制衡', hint: '选择任意张手牌或装备弃置（装备点上方装备栏），然后摸等量的牌' },
  FANJIAN: { cards: [1, 1],  targets: 1, label: '反间', hint: '选 1 张手牌，令一名其他角色选一种花色：其获得此牌并展示，花色不同则受到 1 点伤害' },
  LIJIAN:  { cards: [1, 1],  targets: 2, label: '离间', hint: '弃 1 张手牌，指定 2 名男性角色决斗' },
  JIEYIN:  { cards: [2, 2],  targets: 1, label: '结姻', hint: '弃 2 张手牌，令自己和一名已受伤的男性角色各回复 1 点体力', targetFilter: 'maleWounded' },
  WUSHENG: { cards: [1, 1],  targets: 1, label: '武圣', hint: '选择 1 张红色手牌当【杀】使用', filter: 'red' },
  GUOSE:   { cards: [1, 1],  targets: 1, label: '国色', hint: '选择 1 张方块手牌当【乐不思蜀】使用', filter: 'diamond' },
  LONGDAN: { cards: [1, 1],  targets: 1, label: '龙胆', hint: '选择 1 张【闪】当【杀】使用', filter: 'shan' },
  KUROU:   { cards: [0, 0],  targets: 0, label: '苦肉', hint: '失去 1 点体力，然后摸 2 张牌' },
  QIXI:    { cards: [1, 1],  targets: 1, label: '奇袭', hint: '选择 1 张黑色手牌当【过河拆桥】使用', filter: 'black' },
  WUSHEN:  { cards: [1, 1],  targets: 1, label: '武神', hint: '选择 1 张红桃手牌当【杀】使用；红桃【杀】无距离限制', filter: 'heart' },
  GONGXIN: { cards: [0, 0],  targets: 1, label: '攻心', hint: '选择一名其他角色，观看其手牌，并展示一张红桃牌处置' },
  QINGNANG: { cards: [1, 1], targets: 1, label: '青囊', hint: '弃 1 张手牌，令一名已受伤的角色（可以是自己）回复 1 点体力', targetFilter: 'wounded', allowSelf: true },
  LVXIN: { cards: [1, 1], targets: 1, label: '滤心', hint: '交给一名其他角色 1 张手牌，然后选择令其摸 X 张牌或随机弃置 X 张手牌（X 为游戏轮数，至多 5）' },
  LIMU: { cards: [1, 1], targets: 0, label: '立牧', hint: '选择 1 张方块手牌当【乐不思蜀】贴在自己判定区，然后回复 1 点体力（判定区已有【乐不思蜀】时不能再发动）', filter: 'diamond' },
  HUOJI: { cards: [1, 1], targets: 1, label: '火计', hint: '选择 1 张红色手牌当【火攻】使用，指定有手牌的角色', filter: 'red' },
  PINGXIANG: { cards: [0, 0], targets: 1, label: '平襄', hint: '限定技：减 9 点体力上限（至少保留 1 点），视为对一名其他角色使用九张火【杀】，然后失去【九伐】、手牌上限改为体力上限' },
  RUXIAN: { cards: [0, 0], targets: 0, label: '儒贤', hint: '限定技：令【彰才】对所有点数生效，直到你的下回合开始' },
  JUECHI: { cards: [2, 99], targets: 0, label: '爵制', hint: '弃置至少 2 张手牌或装备，从牌堆随机获得一张点数为 X 的牌（X 为弃牌点数之和对 13 取余，余数 0 则 X=13）；可反复发动' },
  QIANGXI: { cards: [0, 1], targets: 1, label: '强袭', hint: '失去 1 点体力（不选牌），或弃置 1 张武器牌，对攻击范围内一名其他角色造成 1 点伤害', filter: 'weapon', targetFilter: 'attackRange' },
  XIONGLUAN: { cards: [0, 0], targets: 1, label: '雄乱', hint: '限定技：废除你的判定区和装备区（其中的牌全部弃置），指定一名其他角色；直到回合结束，你对其使用牌无距离和次数限制，且其不能使用或打出手牌' },
  QIMOU: { cards: [0, 0], targets: 0, label: '奇谋', hint: '限定技：失去任意点体力 X，本回合计算与其他角色的距离-X，且可以多使用 X 张【杀】' },
  LUANWU: { cards: [0, 0], targets: 0, label: '乱武', hint: '限定技：令所有其他角色依次对与其距离最近的角色使用一张【杀】，否则失去 1 点体力' },
  QUHU: { cards: [1, 1], targets: 1, label: '驱虎', hint: '与一名体力值大于你的角色拼点：你赢则令其对你选择的另一名角色造成 1 点伤害，你输则其对你造成 1 点伤害', targetFilter: 'higherHp' },
  TIANYI: { cards: [1, 1], targets: 1, label: '天义', hint: '与一名角色拼点：你赢则本回合攻击范围无限、可额外使用一张【杀】；你输则本回合不能使用【杀】' },
  JIUCHI: { cards: [1, 1], targets: 0, label: '酒池', hint: '选择一张黑桃手牌当【酒】使用', filter: 'spade' },
  SHUANGXIONG: { cards: [1, 1], targets: 1, label: '双雄', hint: '选择一张与判定牌颜色不同的手牌当【决斗】使用', filter: 'shuangxiong' },
  TIAOXIN: { cards: [0, 0], targets: 1, label: '挑衅', hint: '选择一名攻击范围内含有你的其他角色：其需对你使用一张【杀】，否则你弃置其一张牌', targetFilter: 'tiaoxin' },
  JIJIANG: { cards: [0, 0], targets: 1, label: '激将', hint: '选择一名【杀】的目标：令其他蜀势力角色打出一张【杀】，视为由你使用' },
  LUANJI: { cards: [2, 2], targets: 0, label: '乱击', hint: '选择 2 张花色相同的手牌，当【万箭齐发】使用（打向所有其他角色）', filter: 'luanji' },
  DIMENG: { cards: [0, 0], targets: 2, label: '缔盟', hint: '选择两名其他角色，弃 X 张手牌（X 为两人手牌数之差），令两人交换手牌' },
  JIXI: { cards: [0, 0], targets: 0, label: '急袭', hint: '选择一张【田】当【顺手牵羊】使用' },
  SHI_TUNTIAN: { cards: [0, 0], targets: 0, label: '屯田', hint: '消耗蓄力点，令至多等量名角色各获得一张红桃牌；消耗 3/5/7 点触发凿险' },
  LIESHI: { cards: [0, 0], targets: 0, label: '烈誓', hint: '选择一项：废除判定区并受 1 点火焰伤害 / 弃所有闪 / 弃所有杀；然后令一名角色选择另一项' },
  GUANGU: { cards: [0, 0], targets: 0, label: '观骨', hint: '阳：观看牌堆顶至多四张；阴：观看一名角色至多四张手牌；然后选择一张获得并使用' },
  BOLONG: { cards: [0, 0], targets: 0, label: '驳龙', hint: '令一名其他角色二选一：交给你一张牌并视为你对其使用雷杀，或交给你与你手牌数等量张牌并视为其使用酒' },
  ZHIJIAN: { cards: [1, 1], targets: 1, label: '直谏', hint: '将一张手牌中的装备牌置入一名其他角色的装备区，然后摸一张牌' },
  DUANLIANG: { cards: [1, 1], targets: 1, label: '断粮', hint: '选择 1 张黑色基本牌或装备牌当【兵粮寸断】使用；目标手牌数 ≥ 你的手牌数时对其使用无距离限制', filter: 'blackBasicOrEquip', targetFilter: 'bingliang' },
  // 龙魂：目标数由花色决定，这里用 'suit' 占位
  LONGHUN: { cards: [1, 1],  targets: 'suit', label: '龙魂', hint: '选 1 张牌：红桃当【桃】（不用选目标）、方块当火【杀】（选 1 个目标）；梅花当【闪】、黑桃当【无懈可击】只能在响应时打出', filter: 'longhun' }
}
/** 每回合只能发动一次的技能 */
const ONE_SHOT_SKILLS = ['RENDE', 'ZHIENG', 'LIJIAN', 'JIEYIN', 'GONGXIN', 'QINGNANG', 'FANJIAN', 'LVXIN', 'LIMU', 'QIANGXI', 'XIONGLUAN', 'QIMOU', 'QUHU', 'TIANYI', 'LUANWU', 'DIMENG', 'TIAOXIN']

const me = computed(() => state.value?.players.find((p) => p.you) || null)
const candidates = computed(() => me.value?.candidates || [])
const mePicked = computed(() => !!me.value?.generalPicked)
/** 身份局主公（龙虎斗 / 斗地主没有）；选将阶段用于「主公先选」流程 */
const lordPlayer = computed(() => (state.value?.players || []).find((p) => p.role === 'LORD') || null)
const iAmLord = computed(() => me.value?.role === 'LORD')
/** 主公还没选完时，其他玩家只等待，不展示候选 */
const waitingForLord = computed(() => !!lordPlayer.value && !lordPlayer.value.generalPicked && !iAmLord.value)
/** 主公公开选将后，其他人一旦开始选，主公就不能再改选 / 取消 */
const lordPickFrozen = computed(() => iAmLord.value
  && (state.value?.players || []).some((p) => !p.you && p.generalPicked))
/** 重随前的上一批候选（仍可选） */
const candidatesOld = computed(() => me.value?.candidatesOld || [])
/** 我还能不能整组重随一次 */
const canReroll = computed(() => !!state.value?.canReroll)
/** 候选按「当前批 / 上一批」分组展示 */
const candidateGroups = computed(() => {
  if (state.value?.freeMode) return [{ title: '', list: shownCandidates.value }]
  const groups = [{ title: '', list: candidates.value }]
  if (candidatesOld.value.length) {
    groups.push({ title: '上一批候选（重随前，仍然可以选择）', list: candidatesOld.value })
  }
  return groups
})
const candidatesKey = computed(() => candidates.value.map((c) => c.general).join('|'))
/** 武将池模式对应的选将说明 */
const poolChooseTip = computed(() => {
  const base = '三个随机武将三选一，每人还可以整组重随一次（重随后新旧两批都能选）；已选后也可以取消重选'
  const pool = state.value?.generalPool
  if (pool === 'GODS') return `诸神之战：只从神 / 乐 / 界 / 妖这些特殊武将里随机，${base}`
  if (pool === 'STANDARD') return `标准模式：本局只出普通概率武将（无神 / 乐 / 界 / 妖），${base}`
  return `经典模式：普通武将为主，神 / 乐 / 界 / 妖按各自概率出现，${base}`
})
const pickedGeneral = ref(null)
/** 自由模式下的武将名搜索 */
const candKeyword = ref('')
const allGeneralCount = computed(() => state.value?.generalTotal || candidates.value.length)
const shownCandidates = computed(() => {
  const list = candidates.value
  if (!state.value?.freeMode) return list
  const kw = candKeyword.value.trim()
  return kw ? list.filter((c) => c.general.includes(kw)) : list
})
/** 房主的自由模式开关：直接读写后端状态 */
const freeModeOn = computed({
  get: () => !!state.value?.freeMode,
  set: (v) => { doSetFreeMode(v) }
})

async function doSetFreeMode(v) {
  await guard(() => setFreeMode(roomId, { playerId, freeMode: v }))
}
/** 武将池模式（房主可在等待房切换） */
const generalPoolOn = computed({
  get: () => state.value?.generalPool || 'CLASSIC',
  set: (v) => doSetPool(v)
})
async function doSetPool(v) {
  await guard(() => setGeneralPoolApi(roomId, playerId, v))
}
/** 整组重随一次：成功后提示，失败时 guard 已经弹过错误 */
async function doReroll() {
  const before = candidatesKey.value
  await guard(() => rerollApi(roomId, playerId))
  if (candidatesKey.value !== before) {
    ElMessage.success('已重随一次，新旧两批候选都可以选择')
  }
}
const opponents = computed(() => state.value?.players.filter((p) => !p.you) || [])
const amHost = computed(() => !!me.value && me.value.seat === (state.value?.hostSeat ?? 0))
const isHost = computed(() => amHost.value && state.value?.status === 'WAITING')
const myTurn = computed(() => !!state.value && state.value.currentSeat === state.value.mySeat)
const pending = computed(() => state.value?.pending || null)
/** 选牌弹窗是否收起：收起后仍可在牌桌上查看局势，点弹窗右上角 / 浮动按钮切换 */
const overlayCollapsed = ref(false)
/**
 * 用稳定的字符串做 key。不要 watch 一个每次求值都新建的数组：
 * 轮询会替换整个 state，数组引用每次都变，watch 会误判成「来了新询问」，
 * 于是玩家刚收起弹窗、下一个 1.2s 轮询又把它自动展开。
 */
const overlayKey = computed(() => {
  const p = pending.value
  return p ? `${p.uid ?? ''}#${p.type ?? ''}#${p.yours ? 1 : 0}` : ''
})
watch(overlayKey, () => { overlayCollapsed.value = false })

/** 从弹窗右上角的按钮收起 */
function collapseOverlay() {
  overlayCollapsed.value = true
}

/** 需要自己响应的待办（含出闪 / 出杀 / 求桃 / 无懈 / 弃牌 / 选牌） */
const pendingYours = computed(() => !!pending.value && !!pending.value.yours)

/** 提示条类型：轮到我响应=error，别处有待响应=warning，我的回合=success，其余=info */
const hintType = computed(() => {
  if (pendingYours.value) return 'error'
  if (pending.value) return 'warning'
  if (myTurn.value) return 'success'
  return 'info'
})
/** 顺手牵羊 / 过河拆桥的选牌阶段 */
const pickMode = computed(() => pendingYours.value && pending.value.type === 'PICK_CARD')
/** 左慈【化身】：回合开始 / 结束后更改化身 */
const isHuashenMode = computed(
  () => pendingYours.value && pending.value.type === 'HUASHEN'
)
const huashenOptions = computed(() => pending.value?.generalOptions || [])
/** 左慈【新生】：是否将游戏外武将牌置入化身牌堆 */
const isXinshengMode = computed(
  () => pendingYours.value && pending.value.type === 'XINSHENG'
)
/** 严颜【拒战】：阳 / 阴是否发动 */
const isJuzhanAskMode = computed(
  () => pendingYours.value
    && (pending.value.type === 'JUZHAN_YANG' || pending.value.type === 'JUZHAN_YIN')
)
const huashenChoice = ref(null)
const huashenSkillChoice = ref(null)
const huashenSkillOptions = computed(() => {
  const map = pending.value?.generalSkillOptions || {}
  const g = huashenChoice.value || pending.value?.currentGeneral
  return g ? (map[g] || []) : []
})
const huashenCanConfirm = computed(() => {
  if (!huashenChoice.value) return false
  if (huashenSkillOptions.value.length && !huashenSkillChoice.value) return false
  return true
})
function pickHuashenGeneral(g) {
  huashenChoice.value = g
  huashenSkillChoice.value = null
}
async function doHuashen(general, skill) {
  try {
    const res = await huashenApi(roomId, { playerId, general, skill })
    huashenChoice.value = null
    huashenSkillChoice.value = null
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '化身选择失败')
  }
}
async function doXinsheng(active) {
  try {
    const res = await xinshengApi(roomId, { playerId, active })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '新生选择失败')
  }
}
async function doJuzhan(active) {
  try {
    const res = await juzhanApi(roomId, { playerId, active })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '拒战选择失败')
  }
}

/** 神·张角【三首】：是否亮牌防止伤害 */
const isSanshaoMode = computed(
  () => pendingYours.value && pending.value.type === 'SANSHAO'
)
const sanshaoCards = computed(() => pending.value?.revealedCards || [])
/** 神·张角【肆军】：是否发动 */
const isSijunMode = computed(
  () => pendingYours.value && pending.value.type === 'SIJUN'
)
/** 神·张角【天劫】：选择至多三名角色 */
const isTianjieMode = computed(
  () => pendingYours.value && pending.value.type === 'TIANJIE'
)
const tianjieTargets = ref([])
/** 族荀采【烈誓】：主动选择选项与目标 */
const lieshiMode = ref(false)
const lieshiOption = ref(1)
const lieshiTarget = ref(null)
/** 族荀采【烈誓】：被指定角色选择另一项 */
const isLieshiOtherMode = computed(
  () => pendingYours.value && pending.value.type === 'LIESHI_OTHER'
)
/** 族荀采【蹈节】：选择失去体力 / 锁定技并交付同族角色 */
const isDaojieMode = computed(
  () => pendingYours.value && pending.value.type === 'DAOJIE'
)
const daojieLoseSkill = ref(null)
const daojieTarget = ref(null)

async function doSanshao(active) {
  try {
    const res = await sanshaoApi(roomId, { playerId, active })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '三首选择失败')
  }
}
async function doSijun(active) {
  try {
    const res = await sijunApi(roomId, { playerId, active })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '肆军选择失败')
  }
}
function toggleTianjieTarget(seat) {
  const i = tianjieTargets.value.indexOf(seat)
  if (i >= 0) tianjieTargets.value.splice(i, 1)
  else if (tianjieTargets.value.length < 3) tianjieTargets.value.push(seat)
}
async function doTianjie() {
  try {
    const res = await tianjieApi(roomId, { playerId, targets: tianjieTargets.value })
    tianjieTargets.value = []
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '天劫选择失败')
  }
}
async function doTianjieTargetsEmpty() {
  tianjieTargets.value = []
  await doTianjie()
}
async function doLieshi() {
  try {
    const res = await lieshiApi(roomId, {
      playerId,
      option: lieshiOption.value,
      targetSeat: lieshiTarget.value,
    })
    lieshiMode.value = false
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '烈誓选择失败')
  }
}
async function doLieshiOther(option) {
  try {
    const res = await lieshiOtherApi(roomId, { playerId, option })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '烈誓选择失败')
  }
}
async function doDaojie() {
  try {
    const res = await daojieApi(roomId, {
      playerId,
      loseSkill: daojieLoseSkill.value,
      targetSeat: daojieTarget.value,
    })
    daojieLoseSkill.value = null
    daojieTarget.value = null
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '蹈节选择失败')
  }
}

// ---- 族钟琰 / 族荀淑 / 族王淩 ----
const isGuanguChooseMode = computed(
  () => pendingYours.value && pending.value.type === 'GUANGU'
)
const guanguCards = computed(() => pending.value?.revealedCards || [])
const guanguStartMode = ref(false)
const guanguTarget = ref(null)
const guanguTargets = computed(() =>
  // 阴：观看目标手牌，无手牌的角色不可选（后端同样会拒绝）
  (state.value?.players || []).filter((p) => p.alive && (p.handCount || 0) > 0)
)
// 观骨观看张数（1~4）；阴按所选目标手牌数封顶
const guanguCount = ref(4)
const guanguCountMax = computed(() => {
  if (me.value?.guanguYang) return 4
  const t = guanguTargets.value.find((p) => p.seat === guanguTarget.value)
  return t ? Math.min(4, t.handCount || 0) : 4
})
function pickGuanguTarget(seat) {
  guanguTarget.value = seat
  const t = guanguTargets.value.find((p) => p.seat === seat)
  const max = Math.min(4, t?.handCount || 0)
  if (guanguCount.value > max) guanguCount.value = Math.max(1, max)
}

// 啸咏「首出」展示：n 字牌名本回合是否已使用过
function lenUsedText(n) {
  return n + ((me.value?.usedNameLengths || []).includes(n) ? '已' : '未')
}
function shouchuDetailText() {
  const parts = [1, 2, 3, 4].map(lenUsedText).join('、')
  const x = me.value?.guanguViewed || 0
  return '本回合首出记录：' + parts + '（已=该字数的牌使用过，未=还没用过）。'
    + (x > 0
      ? '【啸咏】X=' + x + '：使用牌名字数为 ' + x + ' 的牌时视为未发动【观骨】（每回合限一次）。'
      : '尚未发动过【观骨】，X 暂无记录。')
}
const isShenjunMode = computed(
  () => pendingYours.value && pending.value.type === 'SHENJUN'
)
const shenjunName = ref(null)
const shenjunTarget = ref(null)
const shenjunTargets = computed(() =>
  (state.value?.players || []).filter((p) => p.alive && p.seat !== state.value?.mySeat)
)
const SHENJUN_TARGET_NAMES = ['杀', '火杀', '雷杀', '决斗', '过河拆桥', '顺手牵羊', '乐不思蜀', '兵粮寸断', '火攻']
const shenjunReady = computed(() =>
  !!shenjunName.value
  && (!SHENJUN_TARGET_NAMES.includes(shenjunName.value) || shenjunTarget.value !== null)
)
const isBaozuMode = computed(
  () => pendingYours.value && pending.value.type === 'BAOZU'
)
const isBolongChoiceMode = computed(
  () => pendingYours.value && pending.value.type === 'BOLONG'
)
const isBolongGiveMode = computed(
  () => pendingYours.value && pending.value.type === 'BOLONG_GIVE'
)
const isBolongTakeMode = computed(
  () => pendingYours.value && pending.value.type === 'BOLONG_TAKE'
)
const bolongStartMode = ref(false)
const bolongTarget = ref(null)
const bolongTargets = computed(() =>
  (state.value?.players || []).filter((p) => p.alive && p.seat !== state.value?.mySeat)
)
const bolongGiveCards = computed(() => pending.value?.revealedCards || [])
const bolongTakeCards = computed(() => pending.value?.revealedCards || [])
const bolongTakeIds = ref([])

function openGuangu() {
  guanguTarget.value = null
  guanguCount.value = 4
  guanguStartMode.value = true
}
function closeGuangu() {
  guanguStartMode.value = false
  guanguTarget.value = null
}
async function doGuangu() {
  try {
    const res = await guanguApi(roomId, {
      playerId,
      targetSeat: me.value?.guanguYang ? null : guanguTarget.value,
      viewCount: guanguCount.value,
    })
    guanguStartMode.value = false
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '观骨选择失败')
  }
}
async function chooseGuangu(cardId) {
  try {
    const res = await guanguChooseApi(roomId, { playerId, cardId })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '观骨选择失败')
  }
}
async function doBaozu(active) {
  try {
    const res = await baozuApi(roomId, { playerId, active })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '保族选择失败')
  }
}
async function doShenjun(use) {
  try {
    const res = await shenjunApi(roomId, {
      playerId,
      name: use ? shenjunName.value : null,
      targetSeat: use ? shenjunTarget.value : null,
    })
    shenjunName.value = null
    shenjunTarget.value = null
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '神君选择失败')
  }
}
function openBolong() {
  bolongTarget.value = null
  bolongStartMode.value = true
}
function closeBolong() {
  bolongStartMode.value = false
  bolongTarget.value = null
}
async function doBolongStart() {
  try {
    const res = await bolongApi(roomId, { playerId, targetSeat: bolongTarget.value })
    bolongStartMode.value = false
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '驳龙选择失败')
  }
}
async function doBolongChoice(option) {
  try {
    const res = await bolongChoiceApi(roomId, { playerId, option })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '驳龙选择失败')
  }
}
async function doBolongGive(cardId) {
  try {
    const res = await bolongGiveApi(roomId, { playerId, cardId })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '驳龙交牌失败')
  }
}
async function doBolongTake() {
  try {
    const res = await bolongTakeApi(roomId, {
      playerId,
      cardIds: [...bolongTakeIds.value],
    })
    bolongTakeIds.value = []
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '驳龙交牌失败')
  }
}
function toggleBolongTake(cardId) {
  const i = bolongTakeIds.value.indexOf(cardId)
  if (i >= 0) bolongTakeIds.value.splice(i, 1)
  else if (bolongTakeIds.value.length < (pending.value?.need || 0)) {
    bolongTakeIds.value.push(cardId)
  }
}
/** 五谷丰登：从亮出的牌里选 1 张 */
const isWuguMode = computed(() => pendingYours.value && pending.value.type === 'WUGU_PICK')
const wuguCards = computed(() => pending.value?.revealedCards || [])
const pickTarget = computed(() => {
  const pd = pending.value
  if (!pd || pd.type !== 'PICK_CARD') return null
  return state.value?.players.find((p) => p.seat === pd.sourceSeat) || null
})

async function doPick(cardId) {
  try {
    const res = await pickCard(roomId, { playerId, cardId })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message || '选牌失败')
  }
}

const isQixingInit = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'QIXING_INIT'
)
const isQixingReplace = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'QIXING_REPLACE'
)
const isShelieMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'SHELIE'
)
const isGongxinMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'GONGXIN'
)
const shelieCards = computed(() => pending.value?.revealedCards || [])
const shelieSuits = computed(() =>
  [...new Set(shelieCards.value.map((c) => c.suit))]
)
const gongxinHand = computed(() => pending.value?.revealedCards || [])
const gongxinTarget = computed(() => {
  const seat = pending.value?.targetSeat
  return state.value?.players.find((p) => p.seat === seat) || null
})
const gongxinCardData = computed(
  () => gongxinHand.value.find((c) => c.id === gongxinCard.value) || null
)
const gongxinHeartIds = computed(() => new Set(pending.value?.options || []))
const isYijiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'YIJI'
)
const yijiCards = computed(() => pending.value?.revealedCards || [])
const yijiCard = ref(null)
const yijiTarget = ref(null)
const yijiPicked = computed(
  () => yijiCards.value.find((c) => c.id === yijiCard.value) || null
)

function resetYiji() {
  yijiCard.value = null
  yijiTarget.value = null
}

async function confirmYiji() {
  if (!yijiCard.value || yijiTarget.value === null) return
  await guard(() => yiji(roomId, {
    playerId,
    cardId: yijiCard.value,
    targetSeat: yijiTarget.value
  }))
  resetYiji()
}

async function giveUpYiji() {
  await guard(() => yiji(roomId, { playerId, cardId: null, targetSeat: null }))
  resetYiji()
}

const isTuxiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'TUXI'
)
/** 突袭可选的座位（后端 options） */
const tuxiSeats = computed(() => {
  const seats = pending.value?.options || []
  return (state.value?.players || []).filter((p) => seats.includes(p.seat))
})
const tuxiTargets = ref([])

function toggleTuxi(seat) {
  const i = tuxiTargets.value.indexOf(seat)
  if (i >= 0) {
    tuxiTargets.value.splice(i, 1)
  } else {
    if (tuxiTargets.value.length >= 2) tuxiTargets.value.shift()
    tuxiTargets.value.push(seat)
  }
}

async function confirmTuxi() {
  const seats = [...tuxiTargets.value]
  tuxiTargets.value = []
  await guard(() => tuxi(roomId, { playerId, targetSeats: seats }))
}

async function skipTuxi() {
  tuxiTargets.value = []
  await guard(() => tuxi(roomId, { playerId, targetSeats: [] }))
}

const isLianyingMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'LIANYING'
)

async function chooseLianying(active) {
  await guard(() => lianying(roomId, { playerId, active }))
}

const isGanglieMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'GANGLIE'
)
const isGanglieChoiceMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'GANGLIE_CHOICE'
)
const ganglieSourceName = computed(() => seatName(pending.value?.sourceSeat))
const ganglieTargetName = computed(() => seatName(pending.value?.sourceSeat))
const ganglieCanDiscard = computed(
  () => (pending.value?.options || []).includes(1)
)

async function chooseGanglie(active) {
  await guard(() => ganglie(roomId, { playerId, active }))
}

async function chooseGanglieChoice(choice) {
  await guard(() => ganglieChoice(roomId, { playerId, choice }))
}

// ---------------- 张角：鬼道 / 雷击 / 黄天 ----------------

const SUITS = [
  { key: 'SPADE', cn: '黑桃', icon: '♠' },
  { key: 'HEART', cn: '红桃', icon: '♥' },
  { key: 'CLUB', cn: '梅花', icon: '♣' },
  { key: 'DIAMOND', cn: '方块', icon: '♦' }
]

const isGuidaoMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'GUIDAO'
)
/** 可用于替换的手牌（后端只给黑色牌） */
const guidaoCards = computed(() => {
  const ids = pending.value?.options || []
  return (state.value?.hand || []).filter((c) => ids.includes(c.id))
})
const guidaoCard = ref(null)

async function confirmGuidao() {
  if (guidaoCard.value == null) return
  const id = guidaoCard.value
  guidaoCard.value = null
  await guard(() => guidao(roomId, { playerId, cardId: id }))
}

async function skipGuidao() {
  guidaoCard.value = null
  await guard(() => guidao(roomId, { playerId, cardId: null }))
}

const guidaoIsGuicai = computed(() => String(pending.value?.prompt || '').includes('鬼才'))

// ---------------- 诸葛亮：观星 ----------------

// ---------------- 小乔：天香 ----------------

const isTianxiangMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'TIANXIANG'
)
const tianxiangCards = computed(() => {
  const ids = pending.value?.options || []
  return (state.value?.hand || []).filter((c) => ids.includes(c.id))
})
const tianxiangSeats = computed(() => {
  const seats = pending.value?.seatOptions || []
  return (state.value?.players || []).filter((p) => seats.includes(p.seat))
})
const tianxiangCard = ref(null)
const tianxiangTarget = ref(null)

async function confirmTianxiang() {
  if (tianxiangCard.value === null || tianxiangTarget.value === null) return
  const cardId = tianxiangCard.value
  const seat = tianxiangTarget.value
  tianxiangCard.value = null
  tianxiangTarget.value = null
  await guard(() => tianxiang(roomId, { playerId, cardId, targetSeat: seat }))
}

async function skipTianxiang() {
  tianxiangCard.value = null
  tianxiangTarget.value = null
  await guard(() => tianxiang(roomId, { playerId, cardId: null, targetSeat: null }))
}

const isTianxiangChoiceMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'TIANXIANG_CHOICE'
)

async function chooseTianxiangOption(option) {
  await guard(() => tianxiangChoice(roomId, { playerId, option }))
}

// ---------------- 神·华佗：滤心 ----------------

const isLvxinChoiceMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'LVXIN_CHOICE'
)
const lvxinTargetHand = computed(() => {
  const t = (state.value?.players || []).find((p) => p.seat === pending.value?.targetSeat)
  return t ? t.handCount : 0
})

async function chooseLvxinOption(option) {
  await guard(() => lvxinChoice(roomId, { playerId, option }))
}

// ---------------- 华雄：耀武 ----------------

const isYaowuMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'YAOWU'
)
const yaowuCanHeal = computed(() => (pending.value?.options || []).includes(1))

async function chooseYaowu(option) {
  await guard(() => yaowu(roomId, { playerId, option }))
}

// ---------------- 开局换牌 ----------------

const isMulliganMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'MULLIGAN'
)

async function chooseMulligan(active) {
  await guard(() => mulligan(roomId, { playerId, active }))
}

// ---------------- 斗地主：叫分抢地主 ----------------

const isBidMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'DIZHU_BID'
)
const bidOptions = computed(() => pending.value?.options || [0])

async function chooseBid(score) {
  await guard(() => bidDizhu(roomId, { playerId, score }))
}

// 斗地主：农民阵亡后，存活农民选择摸两张牌或回复 1 点体力
const isFarmerRewardMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'FARMER_REWARD'
)
async function doFarmerReward(draw) {
  await guard(() => farmerRewardApi(roomId, { playerId, draw }))
}

// ---------------- 夏侯渊：神速 ----------------

const EQUIP_CATEGORIES = new Set(['WEAPON', 'ARMOR', 'PLUS_HORSE', 'MINUS_HORSE', 'TREASURE'])
const isEquipCard = (c) => !!c && EQUIP_CATEGORIES.has(c.category)

const isShensuMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'SHENSU'
)
const isShensuTargetMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'SHENSU_TARGET'
)
const shensuChoices = ref([])
const shensuEquipId = ref(null)
const shensuTargetSeat = ref(null)
const shensuUid = ref(null)
const shensuEquipOptions = computed(() => {
  const list = [...(state.value?.hand || []), ...(me.value?.equips || [])]
  return list.filter(isEquipCard)
})
const shensuTargetPlayers = computed(() =>
  (pending.value?.seatOptions || [])
    .map((s) => state.value?.players.find((p) => p.seat === s))
    .filter(Boolean)
)
const shensuCanConfirm = computed(
  () => shensuChoices.value.length > 0
    && (!shensuChoices.value.includes(2) || !!shensuEquipId.value)
)

function toggleShensuChoice(n) {
  if (n === 2 && !shensuEquipOptions.value.length) {
    ElMessage.warning('你没有可弃置的装备牌，不能选择第 2 项')
    return
  }
  const i = shensuChoices.value.indexOf(n)
  if (i >= 0) {
    shensuChoices.value.splice(i, 1)
    if (n === 2) shensuEquipId.value = null
  } else {
    shensuChoices.value.push(n)
  }
}

async function confirmShensu() {
  if (!shensuCanConfirm.value) return
  await guard(() => shensu(roomId, {
    playerId,
    choices: [...shensuChoices.value],
    equipCardId: shensuChoices.value.includes(2) ? shensuEquipId.value : null
  }))
}

async function skipShensu() {
  shensuChoices.value = []
  shensuEquipId.value = null
  await guard(() => shensu(roomId, { playerId, choices: [], equipCardId: null }))
}

async function chooseShensuTarget() {
  if (shensuTargetSeat.value == null) return
  await guard(() => shensuTarget(roomId, { playerId, targetSeat: shensuTargetSeat.value }))
}

// ---------------- 曹仁：据守 / 解围 ----------------

const isJushouMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'JUSHOU'
)
const isJushouChoiceMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'JUSHOU_CHOICE'
)
const jushouOption = ref(1)
const jushouCardId = ref(null)
const jushouUid = ref(null)
const jushouNonEquipCards = computed(
  () => (state.value?.hand || []).filter((c) => !isEquipCard(c))
)
const jushouEquipCards = computed(
  () => (state.value?.hand || []).filter(isEquipCard)
)

function selectJushouOption(option) {
  if (option === 1 && !jushouNonEquipCards.value.length) return
  if (option === 2 && !jushouEquipCards.value.length) return
  jushouOption.value = option
  jushouCardId.value = null
}

async function chooseJushou(active) {
  await guard(() => jushou(roomId, { playerId, active }))
}

async function confirmJushouChoice() {
  if (!jushouCardId.value) return
  await guard(() => jushouChoice(roomId, {
    playerId,
    option: jushouOption.value,
    cardId: jushouCardId.value
  }))
}

const isJieweiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'JIEWEI'
)
const jieweiDiscardId = ref(null)
const jieweiMoveCardId = ref(null)
const jieweiTargetSeat = ref(null)
const jieweiUid = ref(null)
const jieweiDiscardCards = computed(() => {
  const ids = pending.value?.options || []
  const list = [...(state.value?.hand || []), ...(me.value?.equips || [])]
  return list.filter((c) => ids.includes(c.id))
})
const jieweiFieldCards = computed(() => {
  const out = []
  for (const p of state.value?.players || []) {
    if (!p.alive) continue
    for (const c of p.equips || []) {
      const info = { card: c, ownerSeat: p.seat, ownerName: p.name, kind: 'equip', category: c.category }
      if (jieweiHasTarget(info)) out.push(info)
    }
    for (const c of p.judges || []) {
      const info = { card: c, ownerSeat: p.seat, ownerName: p.name, kind: 'judge', category: c.category }
      if (jieweiHasTarget(info)) out.push(info)
    }
  }
  return out
})

function jieweiSeatValid(info, p) {
  if (!info || !p || !p.alive || p.seat === info.ownerSeat) return false
  if (info.kind === 'equip') {
    if (p.equipDisabled) return false
    return !(p.equips || []).some((e) => e.category === info.category)
  }
  if (p.judgeDisabled) return false
  return !(p.judges || []).some((j) => j.type === info.card.type)
}

function jieweiHasTarget(info) {
  return (state.value?.players || []).some((p) => jieweiSeatValid(info, p))
}

const jieweiSelectedMove = computed(
  () => jieweiFieldCards.value.find((f) => f.card.id === jieweiMoveCardId.value) || null
)
const jieweiTargetPlayers = computed(() =>
  (state.value?.players || []).filter((p) => jieweiSeatValid(jieweiSelectedMove.value, p))
)
const jieweiReady = computed(
  () => !!jieweiDiscardId.value && !!jieweiMoveCardId.value
    && jieweiTargetSeat.value != null
    && jieweiTargetPlayers.value.some((p) => p.seat === jieweiTargetSeat.value)
)

function selectJieweiDiscard(c) {
  jieweiDiscardId.value = jieweiDiscardId.value === c.id ? null : c.id
  if (jieweiDiscardId.value === jieweiMoveCardId.value) {
    jieweiMoveCardId.value = null
    jieweiTargetSeat.value = null
  }
}

function selectJieweiMove(info) {
  jieweiMoveCardId.value = info.card.id
  jieweiTargetSeat.value = null
  if (jieweiDiscardId.value === info.card.id) jieweiDiscardId.value = null
}

async function confirmJiewei() {
  if (!jieweiReady.value) return
  await guard(() => jiewei(roomId, {
    playerId,
    cardId: jieweiDiscardId.value,
    moveCardId: jieweiMoveCardId.value,
    targetSeat: jieweiTargetSeat.value
  }))
}

async function skipJiewei() {
  await guard(() => jiewei(roomId, {
    playerId, cardId: null, moveCardId: null, targetSeat: null
  }))
}

// ---------------- 界·徐盛：破军 ----------------

const isPojunMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'POJUN'
)
const pojunSelected = ref([])
const pojunUid = ref(null)
const pojunTarget = computed(
  () => (state.value?.players || []).find((p) => p.seat === pending.value?.targetSeat) || null
)
const pojunTargetName = computed(() => pojunTarget.value?.name || '目标')
const pojunTargetHp = computed(() => pojunTarget.value?.hp ?? 0)
const pojunHandIds = computed(() => {
  const t = pojunTarget.value
  const ids = pending.value?.options || []
  if (!t) return []
  return ids.slice(0, Math.min(t.handCount || 0, ids.length))
})
const pojunEquipCards = computed(() => {
  const ids = pending.value?.options || []
  return (pojunTarget.value?.equips || []).filter((c) => ids.includes(c.id))
})
function togglePojunCard(id) {
  const i = pojunSelected.value.indexOf(id)
  if (i >= 0) {
    pojunSelected.value.splice(i, 1)
    return
  }
  const max = pending.value?.maxNeed || 0
  if (pojunSelected.value.length >= max) {
    ElMessage.warning(`破军最多扣置 ${max} 张牌`)
    return
  }
  pojunSelected.value.push(id)
}
async function confirmPojun() {
  if (!pojunSelected.value.length) return
  await guard(() => pojun(roomId, { playerId, cardIds: [...pojunSelected.value] }))
}
async function skipPojun() {
  await guard(() => pojun(roomId, { playerId, cardIds: [] }))
}

// ---------------- 妖·周泰：断脉 / 周泰：奋激 ----------------

const isDuanmaiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'DUANMAI'
)
const duanmaiTargetSeat = ref(null)
const duanmaiSeats = computed(() => {
  const ids = pending.value?.seatOptions || []
  return (state.value?.players || []).filter((p) => p.alive && ids.includes(p.seat))
})

async function confirmDuanmai() {
  if (duanmaiTargetSeat.value == null) return
  await guard(() => duanmai(roomId, { playerId, targetSeat: duanmaiTargetSeat.value }))
  duanmaiTargetSeat.value = null
}

async function skipDuanmai() {
  duanmaiTargetSeat.value = null
  await guard(() => duanmai(roomId, { playerId, targetSeat: null }))
}

const isFenjiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'FENJI'
)

async function chooseFenji(active) {
  await guard(() => fenji(roomId, { playerId, active }))
}

// ---------------- 武·陆逊：雄幕 ----------------

const isXiongmStartMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'XIONGMU_START'
)
const isXiongmPutMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'XIONGMU_PUT'
)
const xiongmSelected = ref([])

async function chooseXiongmStart(active) {
  await guard(() => xiongmStart(roomId, { playerId, active }))
  if (!active) xiongmSelected.value = []
}

function toggleXiongmCard(id) {
  const i = xiongmSelected.value.indexOf(id)
  if (i >= 0) xiongmSelected.value.splice(i, 1)
  else xiongmSelected.value.push(id)
}

async function confirmXiongmPut() {
  const ids = [...xiongmSelected.value]
  xiongmSelected.value = []
  await guard(() => xiongmPut(roomId, { playerId, cardIds: ids }))
}

async function skipXiongmPut() {
  xiongmSelected.value = []
  await guard(() => xiongmPut(roomId, { playerId, cardIds: [] }))
}

// ---------------- 神·姜维：九伐 ----------------

const isJiufaStartMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'JIUFA_START'
)
const isJiufaPickMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'JIUFA_PICK'
)
const jiufaCards = computed(() => pending.value?.revealedCards || [])

async function chooseJiufaStart(active) {
  await guard(() => jiufaStart(roomId, { playerId, active }))
}

async function doJiufaPick(cardId) {
  await guard(() => jiufaPick(roomId, { playerId, cardId }))
}

const isGuanxingMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'GUANXING'
)
/** 亮出的所有牌（按牌堆顺序） */
const guanxingAll = computed(() => pending.value?.revealedCards || [])
const guanxingTop = ref([])
const guanxingBottom = ref([])
const guanxingUid = ref(null)

const guanxingTopCards = computed(() =>
  guanxingTop.value.map((id) => guanxingAll.value.find((c) => c.id === id)).filter(Boolean)
)
const guanxingBottomCards = computed(() =>
  guanxingBottom.value.map((id) => guanxingAll.value.find((c) => c.id === id)).filter(Boolean)
)

function initGuanxing() {
  guanxingTop.value = guanxingAll.value.map((c) => c.id)
  guanxingBottom.value = []
}

function moveGuanxingTop(i, dir) {
  const arr = [...guanxingTop.value]
  const j = i + dir
  if (j < 0 || j >= arr.length) return
  const t = arr[i]
  arr[i] = arr[j]
  arr[j] = t
  guanxingTop.value = arr
}

function toGuanxingBottom(id) {
  guanxingTop.value = guanxingTop.value.filter((x) => x !== id)
  guanxingBottom.value = [...guanxingBottom.value, id]
}

function toGuanxingTop(id) {
  guanxingBottom.value = guanxingBottom.value.filter((x) => x !== id)
  guanxingTop.value = [...guanxingTop.value, id]
}

async function confirmGuanxing() {
  await guard(() => guanxing(roomId, {
    playerId,
    topOrder: guanxingTop.value,
    bottomOrder: guanxingBottom.value
  }))
}

// ---------------- 张绣：从谏 ----------------

const isCongjianMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'CONGJIAN'
)
const congjianCards = computed(() => {
  const ids = pending.value?.options || []
  const hand = state.value?.hand || []
  const meNow = (state.value?.players || []).find((p) => p.seat === state.value?.mySeat)
  const equips = meNow?.equips || []
  return [...hand, ...equips].filter((c) => ids.includes(c.id))
})
const congjianTargets = computed(() => {
  const seats = pending.value?.seatOptions || []
  return (state.value?.players || []).filter((p) => seats.includes(p.seat) && p.alive)
})
const congjianCard = ref(null)
const congjianTarget = ref(null)

async function confirmCongjian() {
  if (congjianCard.value === null || congjianTarget.value === null) return
  const cardId = congjianCard.value
  const targetSeat = congjianTarget.value
  congjianCard.value = null
  congjianTarget.value = null
  await guard(() => congjian(roomId, { playerId, cardId, targetSeat }))
}

async function skipCongjian() {
  congjianCard.value = null
  congjianTarget.value = null
  await guard(() => congjian(roomId, { playerId, cardId: null, targetSeat: null }))
}

// ---------------- 界·魏延：狂骨 ----------------

const isKuangguMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'KUANGGU'
)

async function chooseKuanggu(option) {
  await guard(() => kuanggu(roomId, { playerId, option }))
}

// ---------------- 大乔：流离 ----------------

const isLiuliMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'LIULI'
)
/** 可弃置的牌：手牌 + 自己的装备 */
const liuliCards = computed(() => {
  const ids = pending.value?.options || []
  const hand = state.value?.hand || []
  const me = (state.value?.players || []).find((p) => p.seat === state.value?.mySeat)
  const equips = me?.equips || []
  return [...hand, ...equips].filter((c) => ids.includes(c.id))
})
const liuliSeats = computed(() => {
  const seats = pending.value?.seatOptions || []
  return (state.value?.players || []).filter((p) => seats.includes(p.seat))
})
const liuliCard = ref(null)
const liuliTarget = ref(null)

async function confirmLiuli() {
  if (liuliCard.value === null || liuliTarget.value === null) return
  const cardId = liuliCard.value
  const seat = liuliTarget.value
  liuliCard.value = null
  liuliTarget.value = null
  await guard(() => liuli(roomId, { playerId, cardId, targetSeat: seat }))
}

async function skipLiuli() {
  liuliCard.value = null
  liuliTarget.value = null
  await guard(() => liuli(roomId, { playerId, cardId: null, targetSeat: null }))
}

const isLeijiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'LEIJI'
)
/** 雷击目标：其他存活角色 */
const leijiSeats = computed(
  () => (state.value?.players || []).filter((p) => p.alive && p.seat !== state.value?.mySeat)
)
const leijiTarget = ref(null)

async function confirmLeiji() {
  if (leijiTarget.value === null) return
  const seat = leijiTarget.value
  leijiTarget.value = null
  await guard(() => leiji(roomId, { playerId, targetSeat: seat }))
}

async function skipLeiji() {
  leijiTarget.value = null
  await guard(() => leiji(roomId, { playerId, targetSeat: null }))
}

/** 黄天：自己能不能交牌（后端算好，群势力 + 出牌阶段 + 主公张角在场 + 本回合未用） */
const canHuangtian = computed(() => !!state.value?.canHuangtian)
const huangtianMode = ref(false)
const huangtianCard = ref(null)
const huangtianCards = computed(
  () => (state.value?.hand || []).filter((c) => c.type === 'SHAN' || c.type === 'SHANDIAN')
)

function enterHuangtian() {
  if (!canHuangtian.value) return
  huangtianMode.value = true
  huangtianCard.value = null
}

function cancelHuangtian() {
  huangtianMode.value = false
  huangtianCard.value = null
}

async function confirmHuangtian() {
  if (!huangtianCard.value) return
  const id = huangtianCard.value
  huangtianMode.value = false
  huangtianCard.value = null
  await guard(() => huangtian(roomId, { playerId, cardId: id }))
}

// ---------------- 周瑜：反间（目标选花色） ----------------

const isFanjianSuitMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'FANJIAN_SUIT'
)
const fjSuit = ref('')

async function confirmFanjianSuit() {
  if (!fjSuit.value) return
  const suit = fjSuit.value
  fjSuit.value = ''
  await guard(() => fanjianSuit(roomId, { playerId, suit }))
}

const isLierenMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'LIEREN'
)
const isLierenRespMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'LIEREN_RESP'
)
/** 烈刃选中的拼点牌 */
const lierenCard = ref(null)
const lierenTargetName = computed(() => seatName(pending.value?.targetSeat))
const lierenOppName = computed(() => seatName(pending.value?.sourceSeat))
const lierenRevealedText = computed(() => {
  const c = (pending.value?.revealedCards || [])[0]
  return c ? `${c.suit}${c.point}${c.typeCn}（${c.point} 点）` : ''
})

async function confirmLieren() {
  if (!lierenCard.value) return
  await guard(() => lieren(roomId, { playerId, cardId: lierenCard.value }))
  lierenCard.value = null
}

async function giveUpLieren() {
  await guard(() => lieren(roomId, { playerId, cardId: null }))
  lierenCard.value = null
}

// ---------------- 于吉 / 荀彧 / 庞统 / 太史慈 ----------------

const isGuhuoAskMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'GUHUO_ASK'
)
const isQuhuRespMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'QUHU_RESP'
)
const isTianyiRespMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'TIANYI_RESP'
)
const isPindianRespMode = computed(() => isQuhuRespMode.value || isTianyiRespMode.value)
const pindianCard = ref(null)
const pindianRevealedText = computed(() => {
  const c = (pending.value?.revealedCards || [])[0]
  return c ? `${c.suit}${c.point}${c.typeCn}（${c.point} 点）` : ''
})
const pindianOppName = computed(() => seatName(pending.value?.sourceSeat))

async function confirmPindian() {
  if (!pindianCard.value) return
  const fn = isQuhuRespMode.value ? quhuResp : tianyiResp
  await guard(() => fn(roomId, { playerId, cardId: pindianCard.value }))
  pindianCard.value = null
}

const isQuhuDamageMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'QUHU_DAMAGE'
)
const quhuDamageSeats = computed(() =>
  (pending.value?.seatOptions || [])
    .map((s) => state.value?.players.find((p) => p.seat === s))
    .filter(Boolean)
)
async function chooseQuhuDamage(seat) {
  await guard(() => quhuDamage(roomId, { playerId, targetSeat: seat }))
}

const isJiemingMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'JIEMING'
)
const jiemingSeats = computed(() =>
  (pending.value?.seatOptions || [])
    .map((s) => state.value?.players.find((p) => p.seat === s))
    .filter(Boolean)
)
async function chooseJieming(seat) {
  await guard(() => jieming(roomId, { playerId, targetSeat: seat }))
}

const isNieyuMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'NIEYU'
)
async function chooseNieyu(use) {
  await guard(() => nieyu(roomId, { playerId, use }))
}

// ---------------- 颜良文丑 / 董卓 ----------------

const isShuangxiongMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'SHUANGXIONG'
)
async function chooseShuangxiong(active) {
  await guard(() => shuangxiong(roomId, { playerId, active }))
}

const isZhijiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'ZHIJI'
)
async function chooseZhiji(option) {
  await guard(() => zhiji(roomId, { playerId, option }))
}

// ---------------- 刘禅 / 孙策 ----------------

const mySkillNames = computed(() => (me.value?.skills || []).map((s) => s.name))
const hasJijiang = computed(() => mySkillNames.value.includes('JIJIANG'))

// 享乐：杀的使用者选择弃基本牌 / 不弃
const isXiangleMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'XIANGLE'
)
const xiangleCardId = ref(null)
const xiangleCards = computed(() =>
  (state.value?.hand || []).filter((c) => ['SHA', 'HUOSHA', 'LEISHA', 'SHAN', 'TAO', 'JIU'].includes(c.type))
)
async function confirmXiangle() {
  if (!xiangleCardId.value) return
  await guard(() => xiangleApi(roomId, { playerId, cardId: xiangleCardId.value }))
  xiangleCardId.value = null
}
async function skipXiangle() {
  await guard(() => xiangleApi(roomId, { playerId, cardId: null }))
  xiangleCardId.value = null
}

// 放权：是否跳过出牌阶段
const isFangquanMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'FANGQUAN'
)
async function chooseFangquan(skip) {
  await guard(() => fangquanApi(roomId, { playerId, skip }))
}

// 放权：结束阶段弃一张手牌，选一名角色获得额外回合
const isFangquanEndMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'FANGQUAN_END'
)
const fangquanEndCard = ref(null)
const fangquanEndTarget = ref(null)
const fangquanTargets = computed(() =>
  (pending.value?.seatOptions || [])
    .map((s) => state.value?.players.find((p) => p.seat === s))
    .filter(Boolean)
)
async function confirmFangquanEnd() {
  if (!fangquanEndCard.value || fangquanEndTarget.value == null) return
  await guard(() => fangquanEndApi(roomId, {
    playerId, cardId: fangquanEndCard.value, targetSeat: fangquanEndTarget.value,
  }))
  fangquanEndCard.value = null
  fangquanEndTarget.value = null
}
async function skipFangquanEnd() {
  await guard(() => fangquanEndApi(roomId, { playerId, cardId: null, targetSeat: null }))
  fangquanEndCard.value = null
  fangquanEndTarget.value = null
}

// 激将：响应【杀】时（南蛮 / 决斗 / 借刀）请蜀势力角色代出
const canJijiangResponse = computed(() =>
  hasJijiang.value && !!pending.value && pending.value.yours
    && ['SHA_RESP', 'JUEDOU', 'JIEDA'].includes(pending.value.type)
)
async function callJijiangResponse() {
  await guard(() => jijiangApi(roomId, { playerId, targets: [] }))
}
// 激将：待蜀势力角色响应
const isJijiangMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'JIJIANG'
)
const jijiangCards = computed(() =>
  (state.value?.hand || []).filter((c) => (pending.value?.options || []).includes(c.id))
)
async function chooseJijiangCard(cardId) {
  await guard(() => jijiangApi(roomId, { playerId, cardId }))
}
async function declineJijiang() {
  await guard(() => jijiangApi(roomId, { playerId, cardId: null }))
}
// 激将：出牌阶段主动使用（刘禅觉醒后，技能按钮）
const jijiangMode = ref(false)
const jijiangTarget = ref(null)
const jijiangTargets = computed(() =>
  (state.value?.players || []).filter((p) => p.alive && p.seat !== state.value?.mySeat)
)
function openJijiang() {
  jijiangMode.value = true
  jijiangTarget.value = null
}
async function confirmJijiang() {
  if (jijiangTarget.value == null) return
  await guard(() => jijiangApi(roomId, { playerId, targets: [jijiangTarget.value] }))
  jijiangMode.value = false
  jijiangTarget.value = null
}

// 制霸：吴势力角色向主公孙策发起拼点
const lordHasZhibaa = computed(() =>
  (lordPlayer.value?.skills || []).some((s) => s.name === 'ZHIBAA')
)
const canZhibaa = computed(() =>
  !!me.value && canPlayNow.value && !pending.value && me.value.kingdom === '吴'
    && me.value.role !== 'LORD' && !me.value.zhibaaUsed && lordHasZhibaa.value
)
const zhibaaMode = ref(false)
const zhibaaCardId = ref(null)
function openZhibaa() {
  zhibaaMode.value = true
  zhibaaCardId.value = null
}
async function confirmZhibaa() {
  if (!zhibaaCardId.value) return
  await guard(() => zhibaaApi(roomId, { playerId, cardId: zhibaaCardId.value }))
  zhibaaMode.value = false
  zhibaaCardId.value = null
}
const isZhibaaAcceptMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'ZHIBAA_ACCEPT'
)
async function chooseZhibaaAccept(accept) {
  await guard(() => zhibaaAcceptApi(roomId, { playerId, accept }))
}
const isZhibaaRespMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'ZHIBAA_RESP'
)
const zhibaaRespCardId = ref(null)
const zhibaaRespCards = computed(() =>
  (state.value?.hand || []).filter((c) => (pending.value?.options || []).includes(c.id))
)
async function confirmZhibaaResp() {
  if (!zhibaaRespCardId.value) return
  await guard(() => zhibaaRespApi(roomId, { playerId, cardId: zhibaaRespCardId.value }))
  zhibaaRespCardId.value = null
}

// ---------------- 势邓艾 / 张昭张纮 ----------------

const hasShiDengAi = computed(() => mySkillNames.value.includes('SHI_TUNTIAN'))
const shiEquipmentCategories = ['WEAPON', 'ARMOR', 'PLUS_HORSE', 'MINUS_HORSE', 'TREASURE']
const shiHandEquipments = computed(() =>
  (state.value?.hand || []).filter((c) => shiEquipmentCategories.includes(c.category))
)

// 势邓艾【屯田】
const shiTuntianMode = ref(false)
const shiTuntianAmount = ref(1)
const shiTuntianTargets = ref([])
const shiTuntianAllTargets = computed(() =>
  (state.value?.players || []).filter((p) => p.alive)
)
function openShiTuntian() {
  shiTuntianMode.value = true
  shiTuntianAmount.value = Math.max(1, Math.min(1, me.value?.shiCharge || 1))
  shiTuntianTargets.value = []
}
function toggleShiTuntianTarget(seat) {
  const arr = shiTuntianTargets.value
  const i = arr.indexOf(seat)
  if (i >= 0) arr.splice(i, 1)
  else if (arr.length < shiTuntianAmount.value) arr.push(seat)
}
function closeShiTuntian() {
  shiTuntianMode.value = false
  shiTuntianTargets.value = []
}

// 族荀采【烈誓】
const lieshiAllTargets = computed(() =>
  (state.value?.players || []).filter((p) => p.alive)
)
function openLieshi() {
  lieshiOption.value = 1
  lieshiTarget.value = null
  lieshiMode.value = true
}
function closeLieshi() {
  lieshiMode.value = false
  lieshiTarget.value = null
}
async function confirmShiTuntian() {
  const amount = Math.max(1, Number(shiTuntianAmount.value) || 1)
  await guard(() => shiTuntianApi(roomId, {
    playerId, consumed: amount, targets: [...shiTuntianTargets.value],
  }))
  shiTuntianMode.value = false
  shiTuntianTargets.value = []
}

// 张昭张纮【直谏】
const zhijianMode = ref(false)
const zhijianCardId = ref(null)
const zhijianTarget = ref(null)
const zhijianTargets = computed(() =>
  (state.value?.players || []).filter((p) => p.alive && p.seat !== state.value?.mySeat)
)
function openZhijian() {
  zhijianMode.value = true
  zhijianCardId.value = null
  zhijianTarget.value = null
}
async function confirmZhijian() {
  if (zhijianCardId.value == null || zhijianTarget.value == null) return
  await guard(() => zhijianApi(roomId, {
    playerId, cardId: zhijianCardId.value, targetSeat: zhijianTarget.value,
  }))
  zhijianMode.value = false
  zhijianCardId.value = null
  zhijianTarget.value = null
}

// 势邓艾【急袭】：结束阶段
const isShiJixiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'SHI_JIXI'
)
const shiJixiCostId = ref(null)
const shiJixiChosen = ref([])
const shiJixiCostCards = computed(() => pending.value?.revealedCards || [])
const shiJixiCurrent = computed(() =>
  (state.value?.players || []).find((p) => p.seat === pending.value?.sourceSeat) || null
)
const shiJixiTargets = computed(() =>
  (pending.value?.seatOptions || [])
    .map((s) => (state.value?.players || []).find((p) => p.seat === s))
    .filter(Boolean)
)
function chooseShiJixiCost(cardId) {
  shiJixiCostId.value = shiJixiCostId.value === cardId ? null : cardId
}
function chooseRandomShiJixiCost() {
  shiJixiCostId.value = -1
}
function toggleShiJixiTarget(seat) {
  const arr = shiJixiChosen.value
  const i = arr.indexOf(seat)
  if (i >= 0) arr.splice(i, 1)
  else arr.push(seat)
}
async function confirmShiJixi() {
  if (shiJixiCostId.value == null || !shiJixiChosen.value.length) return
  await guard(() => shiJixiApi(roomId, {
    playerId, costCardId: shiJixiCostId.value, targets: [...shiJixiChosen.value],
  }))
  shiJixiCostId.value = null
  shiJixiChosen.value = []
}
async function declineShiJixi() {
  await guard(() => shiJixiApi(roomId, {
    playerId, costCardId: null, targets: [],
  }))
  shiJixiCostId.value = null
  shiJixiChosen.value = []
}

// 张昭张纮【固政】
const isGuzhengMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'GUZHENG'
)
const guzhengCardId = ref(null)
const guzhengCards = computed(() => pending.value?.revealedCards || [])
const guzhengTarget = computed(() =>
  (state.value?.players || []).find((p) => p.seat === pending.value?.sourceSeat) || null
)
async function confirmGuzheng(cardId) {
  await guard(() => guzhengApi(roomId, { playerId, cardId }))
  guzhengCardId.value = null
}
async function declineGuzheng() {
  await guard(() => guzhengApi(roomId, { playerId, cardId: null }))
  guzhengCardId.value = null
}

const isBengkuiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'BENGKUI'
)
async function chooseBengkui(option) {
  await guard(() => bengkui(roomId, { playerId, option }))
}

const isBaonueMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'BAONUE'
)
async function chooseBaonue(active) {
  await guard(() => baonue(roomId, { playerId, active }))
}

// 斗地主地主【飞扬】：选一种判定跳过 + 弃 2 张手牌
const isFeiyangMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'FEIYANG'
)
const feiyangJudge = ref(null)
function judgeLabel(id) {
  const j = (me.value?.judges || []).find((x) => x.id === id)
  return j ? j.typeCn : '判定牌'
}
async function confirmFeiyang() {
  if (!feiyangJudge.value) {
    ElMessage.warning('请选择要跳过的那种判定')
    return
  }
  if (selectedDiscards.value.length !== 2) {
    ElMessage.warning('请选择 2 张手牌')
    return
  }
  await guard(() => feiyangApi(roomId, {
    playerId,
    judgeCardId: feiyangJudge.value,
    cardIds: [...selectedDiscards.value],
  }))
  selectedDiscards.value = []
  feiyangJudge.value = null
}
async function declineFeiyang() {
  await guard(() => feiyangApi(roomId, { playerId, judgeCardId: null, cardIds: [] }))
  selectedDiscards.value = []
  feiyangJudge.value = null
}

// ---------------- 鲁肃 / 张郃 / 邓艾 ----------------

// 好施：是否多摸两张
const isHaoshiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'HAOSHI'
)
async function chooseHaoshi(active) {
  await guard(() => haoshiApi(roomId, { playerId, active }))
}

// 好施：交出一半手牌
const isHaoshiGiveMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'HAOSHI_GIVE'
)
const haoshiGiveIds = ref([])
const haoshiGiveTarget = ref(null)
const haoshiGiveCards = computed(() => {
  const ids = pending.value?.options || []
  return (state.value?.hand || []).filter((c) => ids.includes(c.id))
})
function toggleHaoshiGive(id) {
  const i = haoshiGiveIds.value.indexOf(id)
  if (i >= 0) { haoshiGiveIds.value.splice(i, 1); return }
  if (haoshiGiveIds.value.length >= (pending.value?.need || 0)) return
  haoshiGiveIds.value.push(id)
}
async function confirmHaoshiGive() {
  if (haoshiGiveIds.value.length !== pending.value.need || haoshiGiveTarget.value == null) return
  await guard(() => haoshiGiveApi(roomId, {
    playerId,
    cardIds: [...haoshiGiveIds.value],
    targetSeat: haoshiGiveTarget.value,
  }))
  haoshiGiveIds.value = []
  haoshiGiveTarget.value = null
}

// 缔盟：弃 X 张手牌
const isDimengMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'DIMENG'
)
const dimengIds = ref([])
function toggleDimengCard(id) {
  const i = dimengIds.value.indexOf(id)
  if (i >= 0) { dimengIds.value.splice(i, 1); return }
  if (dimengIds.value.length >= (pending.value?.need || 0)) return
  dimengIds.value.push(id)
}
async function confirmDimeng() {
  if (dimengIds.value.length !== pending.value.need) return
  await guard(() => dimengApi(roomId, { playerId, cardIds: [...dimengIds.value] }))
  dimengIds.value = []
}

// 巧变：弃一张手牌跳过当前阶段
const isQiaobianMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'QIAOBIAN'
)
const qiaobianCardId = ref(null)
async function confirmQiaobian() {
  if (qiaobianCardId.value == null) return
  await guard(() => qiaobianApi(roomId, { playerId, cardIds: [qiaobianCardId.value] }))
  qiaobianCardId.value = null
}
async function declineQiaobian() {
  await guard(() => qiaobianApi(roomId, { playerId, cardIds: [] }))
  qiaobianCardId.value = null
}

// 巧变：跳过摸牌后拿牌
const isQiaobianTakeMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'QIAOBIAN_TAKE'
)
const qiaobianTakeSeats = ref([])
function toggleQiaobianTake(seat) {
  const i = qiaobianTakeSeats.value.indexOf(seat)
  if (i >= 0) qiaobianTakeSeats.value.splice(i, 1)
  else if (qiaobianTakeSeats.value.length < 2) qiaobianTakeSeats.value.push(seat)
}
async function confirmQiaobianTake() {
  if (!qiaobianTakeSeats.value.length) return
  await guard(() => qiaobianTakeApi(roomId, {
    playerId, targetSeats: [...qiaobianTakeSeats.value],
  }))
  qiaobianTakeSeats.value = []
}
async function skipQiaobianTake() {
  await guard(() => qiaobianTakeApi(roomId, { playerId, targetSeats: [] }))
  qiaobianTakeSeats.value = []
}

// 巧变：跳过出牌后移牌
const isQiaobianMoveMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'QIAOBIAN_MOVE'
)
const qiaobianMoveCardId = ref(null)
const qiaobianMoveTarget = ref(null)
const qiaobianFieldCards = computed(() => {
  const out = []
  for (const p of state.value?.players || []) {
    if (!p.alive) continue
    for (const c of p.equips || []) out.push({ card: c, ownerSeat: p.seat, ownerName: p.name, kind: 'equip', category: c.category })
    for (const c of p.judges || []) out.push({ card: c, ownerSeat: p.seat, ownerName: p.name, kind: 'judge', category: c.category })
  }
  return out.filter((f) => qiaobianHasTarget(f))
})
function qiaobianHasTarget(info) {
  return (state.value?.players || []).some((p) => jieweiSeatValid(info, p))
}
const qiaobianSelectedMove = computed(
  () => qiaobianFieldCards.value.find((f) => f.card.id === qiaobianMoveCardId.value) || null
)
const qiaobianMoveTargets = computed(() =>
  (state.value?.players || []).filter((p) => jieweiSeatValid(qiaobianSelectedMove.value, p))
)
const qiaobianMoveReady = computed(
  () => !!qiaobianMoveCardId.value && qiaobianMoveTarget.value != null
    && qiaobianMoveTargets.value.some((p) => p.seat === qiaobianMoveTarget.value)
)
function selectQiaobianMove(info) {
  qiaobianMoveCardId.value = info.card.id
  qiaobianMoveTarget.value = null
}
async function confirmQiaobianMove() {
  if (!qiaobianMoveReady.value) return
  await guard(() => qiaobianMoveApi(roomId, {
    playerId,
    moveCardId: qiaobianMoveCardId.value,
    targetSeat: qiaobianMoveTarget.value,
  }))
  qiaobianMoveCardId.value = null
  qiaobianMoveTarget.value = null
}
async function skipQiaobianMove() {
  await guard(() => qiaobianMoveApi(roomId, {
    playerId, moveCardId: null, targetSeat: null,
  }))
  qiaobianMoveCardId.value = null
  qiaobianMoveTarget.value = null
}

// 屯田
const isTuntianMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'TUNTIAN'
)
async function chooseTuntian(active) {
  await guard(() => tuntianApi(roomId, { playerId, active }))
}

// 急袭（主动技能，面板自选【田】+ 目标）
const jixiMode = ref(false)
const jixiCardId = ref(null)
const jixiTarget = ref(null)
const jixiTargets = computed(() =>
  (state.value?.players || []).filter((p) => p.alive && p.seat !== state.value?.mySeat
    && (p.distance ?? 99) <= 1)
)
function openJixi() {
  jixiMode.value = true
  jixiCardId.value = null
  jixiTarget.value = null
}
async function confirmJixi() {
  if (!jixiCardId.value || jixiTarget.value == null) return
  await guard(() => jixiApi(roomId, {
    playerId, tianCardId: jixiCardId.value, targetSeat: jixiTarget.value,
  }))
  jixiMode.value = false
  jixiCardId.value = null
  jixiTarget.value = null
}

// ---------------- 曹丕 ----------------

const isXingshangMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'XINGSHANG'
)
async function chooseXingshang(active) {
  await guard(() => xingshang(roomId, { playerId, active }))
}

const isFangzhuMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'FANGZHU'
)
async function chooseFangzhu(targetSeat) {
  await guard(() => fangzhu(roomId, { playerId, targetSeat }))
}

const isSongweiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'SONGWEI'
)
async function chooseSongwei(active) {
  await guard(() => songwei(roomId, { playerId, active }))
}

/** 【放逐】可选目标：pending.seatOptions */
const fangzhuOptions = computed(() => {
  const pd = pending.value
  if (!pd || pd.type !== 'FANGZHU') return []
  return (state.value?.players || []).filter((p) => (pd.seatOptions || []).includes(p.seat))
})

// ---------------- 孙坚 / 孟获 / 庞德 / 贾诩 ----------------

/** 【英魂】当前选择的选项（1 = 摸 X 弃 1，2 = 摸 1 弃 X） */
const yinghunMode = ref(1)

const isYinghunMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'YINGHUN'
)
const yinghunOptions = computed(() => {
  const pd = pending.value
  if (!pd || pd.type !== 'YINGHUN') return []
  return (state.value?.players || []).filter((p) => (pd.seatOptions || []).includes(p.seat))
})
async function chooseYinghun(targetSeat) {
  if (targetSeat === null) {
    await guard(() => yinghun(roomId, { playerId, active: false, mode: 1, targetSeat: null }))
    return
  }
  await guard(() => yinghun(roomId, {
    playerId, active: true, mode: yinghunMode.value, targetSeat
  }))
}

const isZaiqiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'ZAIQI'
)
async function chooseZaiqi(active) {
  await guard(() => zaiqi(roomId, { playerId, active }))
}

const isJianduMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'JIANDU'
)
/** 【鞬出】目标与其装备区的牌 */
const jianduTarget = computed(() => {
  const pd = pending.value
  if (!pd || pd.type !== 'JIANDU') return null
  return (state.value?.players || []).find((p) => p.seat === pd.targetSeat) || null
})
const jianduTargetName = computed(() => jianduTarget.value?.name || '目标')
const jianduEquips = computed(() => {
  const pd = pending.value
  if (!pd || pd.type !== 'JIANDU') return []
  const ids = pd.options || []
  return (jianduTarget.value?.equips || []).filter((c) => ids.includes(c.id))
})
async function chooseJiandu(cardId) {
  await guard(() => jiandu(roomId, { playerId, cardId }))
}

const isLuanwuMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'LUANWU'
)
/** 【乱武】可用的【杀】来自手牌，目标来自 pending.seatOptions */
const luanwuCard = ref(null)
const luanwuCards = computed(() => {
  const pd = pending.value
  if (!pd || pd.type !== 'LUANWU') return []
  const ids = pd.options || []
  return (state.value?.hand || []).filter((c) => ids.includes(c.id))
})
const luanwuTargets = computed(() => {
  const pd = pending.value
  if (!pd || pd.type !== 'LUANWU') return []
  return (state.value?.players || []).filter((p) => (pd.seatOptions || []).includes(p.seat))
})
async function chooseLuanwu(targetSeat) {
  if (targetSeat === null) {
    await guard(() => luanwu(roomId, { playerId, cardId: null, targetSeat: null }))
    luanwuCard.value = null
    return
  }
  await guard(() => luanwu(roomId, {
    playerId, cardId: luanwuCard.value, targetSeat
  }))
  luanwuCard.value = null
}

async function chooseGuhuoAsk(doubt) {
  await guard(() => guhuoAsk(roomId, { playerId, doubt }))
}

// 蛊惑发动面板
const guhuoMode = ref(false)
const guhuoCard = ref(null)
const guhuoType = ref('SHA')
const guhuoQuestioner = ref(null)
const guhuoTargets = ref([])
const GUHUO_TYPES = [
  { value: 'SHA', label: '杀', target: 1 },
  { value: 'TAO', label: '桃', target: 1 },
  { value: 'WUZHONG', label: '无中生有', target: 0 },
  { value: 'JUEDOU', label: '决斗', target: 1 },
  { value: 'GUOHE', label: '过河拆桥', target: 1 },
  { value: 'SHUNSHOU', label: '顺手牵羊', target: 1 },
  { value: 'NANMAN', label: '南蛮入侵', target: 0 },
  { value: 'WANJIAN', label: '万箭齐发', target: 0 },
  { value: 'TAOYUAN', label: '桃园结义', target: 0 },
  { value: 'WUGU', label: '五谷丰登', target: 0 }
]
const guhuoRule = computed(() => GUHUO_TYPES.find((t) => t.value === guhuoType.value))
const guhuoNeedTarget = computed(() => (guhuoRule.value?.target || 0) > 0)
const guhuoSeats = computed(() =>
  (state.value?.players || []).filter((p) => p.alive && p.seat !== state.value?.mySeat)
)
const guhuoTargetSeats = computed(() => {
  const all = (state.value?.players || []).filter((p) => p.alive)
  if (guhuoType.value === 'TAO') return all.filter((p) => p.seat === state.value?.mySeat && p.hp < p.maxHp)
  return all.filter((p) => p.seat !== state.value?.mySeat)
})
const guhuoReady = computed(
  () => !!guhuoCard.value && guhuoQuestioner.value !== null
    && (!guhuoNeedTarget.value || guhuoTargets.value.length === 1)
)

function enterGuhuo() {
  guhuoMode.value = true
  guhuoCard.value = null
  guhuoType.value = 'SHA'
  guhuoQuestioner.value = null
  guhuoTargets.value = []
  skillMode.value = false
  selectedCard.value = null
  selectedTargets.value = []
}
function cancelGuhuo() {
  guhuoMode.value = false
  guhuoCard.value = null
  guhuoQuestioner.value = null
  guhuoTargets.value = []
}
function pickGuhuoType(v) {
  guhuoType.value = v
  guhuoTargets.value = []
}
function toggleGuhuoTarget(seat) {
  guhuoTargets.value = guhuoTargets.value.includes(seat) ? [] : [seat]
}
async function confirmGuhuo() {
  if (!guhuoReady.value) return
  await guard(() => guhuo(roomId, {
    playerId,
    cardId: guhuoCard.value,
    declaredType: guhuoType.value,
    questionSeat: guhuoQuestioner.value,
    targets: [...guhuoTargets.value]
  }))
  cancelGuhuo()
}

// 连环：重铸或当铁索使用
const lianhuanMode = ref(false)
const lianhuanCard = ref(null)
const lianhuanTargets = ref([])
const lianhuanReady = computed(() => !!lianhuanCard.value)
function enterLianhuan() {
  lianhuanMode.value = true
  lianhuanCard.value = null
  lianhuanTargets.value = []
  skillMode.value = false
}
function cancelLianhuan() {
  lianhuanMode.value = false
  lianhuanCard.value = null
  lianhuanTargets.value = []
}
function toggleLianhuanTarget(seat) {
  const i = lianhuanTargets.value.indexOf(seat)
  if (i >= 0) lianhuanTargets.value.splice(i, 1)
  else if (lianhuanTargets.value.length < 2) lianhuanTargets.value.push(seat)
}
async function confirmLianhuan(asTieSuo) {
  if (!lianhuanReady.value) return
  if (asTieSuo && !lianhuanTargets.value.length) {
    ElMessage.warning('请选择 1-2 名角色')
    return
  }
  await guard(() => useSkill(roomId, {
    playerId,
    skill: 'LIANHUAN',
    cardIds: [lianhuanCard.value],
    targets: asTieSuo ? [...lianhuanTargets.value] : []
  }))
  cancelLianhuan()
}

const isLuoyiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'LUOYI'
)

async function chooseLuoyi(active) {
  await guard(() => luoyi(roomId, { playerId, active }))
}

const isStarMode = computed(
  () => isQixingInit.value || isQixingReplace.value || isShelieMode.value
    || isGongxinMode.value || isYijiMode.value || isLuoyiMode.value
    || isLierenMode.value || isLierenRespMode.value
    || isGanglieMode.value || isGanglieChoiceMode.value || isTuxiMode.value
    || isLianyingMode.value
    || isShensuMode.value || isShensuTargetMode.value
    || isJushouMode.value || isJushouChoiceMode.value || isJieweiMode.value
    || isPojunMode.value
    || isDuanmaiMode.value || isFenjiMode.value
    || isGuhuoAskMode.value || isPindianRespMode.value || isQuhuDamageMode.value
    || isJiemingMode.value || isNieyuMode.value
    || isShuangxiongMode.value || isBengkuiMode.value || isBaonueMode.value
    || isZhijiMode.value
    || isXiangleMode.value || isFangquanMode.value || isFangquanEndMode.value
    || isJijiangMode.value || jijiangMode.value
    || isZhibaaAcceptMode.value || isZhibaaRespMode.value || zhibaaMode.value
    || shiTuntianMode.value || zhijianMode.value
    || isShiJixiMode.value || isGuzhengMode.value
    || isHuashenMode.value || isXinshengMode.value || isJuzhanAskMode.value
    || isSanshaoMode.value || isSijunMode.value || isTianjieMode.value
    || lieshiMode.value || isLieshiOtherMode.value || isDaojieMode.value
    || isGuanguChooseMode.value || guanguStartMode.value
    || isShenjunMode.value || isBaozuMode.value
    || isBolongChoiceMode.value || isBolongGiveMode.value || isBolongTakeMode.value || bolongStartMode.value
    || isXingshangMode.value || isFangzhuMode.value || isSongweiMode.value
    || isYinghunMode.value || isZaiqiMode.value || isJianduMode.value || isLuanwuMode.value
)
/** 七星：起始固定 4 张；替换时最多 min(手牌, 星) 张 */
const starMax = computed(() => {
  const pd = pending.value
  if (!pd) return 0
  return isQixingInit.value ? 4 : (pd.maxNeed || 0)
})
const starReady = computed(() => {
  if (isQixingInit.value) return qixingHand.value.length === 4
  return qixingHand.value.length >= 1
    && qixingHand.value.length === qixingStars.value.length
    && qixingHand.value.length <= starMax.value
})
const starLabel = computed(() => {
  if (isQixingInit.value) return `选择 4 张作为起始手牌（${qixingHand.value.length}/4）`
  return `替换 ${qixingHand.value.length} 张（手牌 ↔ 星，需等量）`
})
const starCard = (id) =>
  (state.value?.hand || []).find((c) => c.id === id)
const starFor = (id) => (me.value?.stars || []).find((c) => c.id === id)

// 白名单：只有 /respond 真正支持的询问才走「点手牌直接打出 + 放弃」这条通用通道。
// 技能面板类询问（天香 / 流离 / 观星 / 鬼道…）一律不进这里，避免误调 /respond。
const RESPOND_TYPES = [
  'SHAN', 'SHA_RESP', 'SHAN_RESP', 'JUEDOU', 'TAO', 'NULLIFY', 'JIEDA', 'LONGDAO', 'GUANSHI',
  'HUOGONG_SHOW', 'HUOGONG_DISCARD', 'TIAOXIN'
]
const isRespondMode = computed(
  () => !!pending.value && pending.value.yours && RESPOND_TYPES.includes(pending.value.type)
)
const isDiscardMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'DISCARD'
)
const RESPOND_HINTS = {
  HUOGONG_SHOW: '请选择要展示的手牌（手牌高亮）',
  HUOGONG_DISCARD: '可弃一张同花色手牌造成 1 点火焰伤害',
  JIEDA: '请对被指定的角色使用一张【杀】（手牌高亮）；装备了朱雀羽扇可先点「火杀」再出普通杀；不出杀就点「放弃」，把武器交给对方',
  TIAOXIN: '请对姜维使用一张【杀】（手牌高亮）；不出杀就点「放弃」，姜维会弃置你的一张牌'
}
const respondHint = computed(() => {
  const t = pending.value && pending.value.type
  if (RESPOND_HINTS[t]) return RESPOND_HINTS[t]
  if (t === 'NULLIFY') {
    return (pending.value.prompt || '是否打出【无懈可击】？') + '（无懈可以层层反无懈，点亮的牌即为可用的无懈可击）'
  }
  return pending.value?.prompt || '请选择要打出的牌（手牌高亮）'
})
const isGuanshiMode = computed(
  () => !!pending.value && pending.value.yours && pending.value.type === 'GUANSHI'
)
const canPlayNow = computed(
  () =>
    state.value?.status === 'PLAYING' &&
    myTurn.value &&
    state.value?.phase === 'PLAY' &&
    !pending.value
)
const canEndPlay = canPlayNow
/** 神·诸葛亮结束阶段：等待发动狂风 / 大雾或结束回合 */
const endPhaseWaiting = computed(
  () => !!state.value?.endPhaseWaiting && myTurn.value && state.value?.phase === 'END'
)
const endPhaseSkills = computed(() => state.value?.endPhaseSkills || [])
const canKuangfeng = computed(
  () => endPhaseWaiting.value && endPhaseSkills.value.includes('KUANGFENG') && !endSkillMode.value
)
const canDawu = computed(
  () => endPhaseWaiting.value && endPhaseSkills.value.includes('DAWU') && !endSkillMode.value
)
const endSkillReady = computed(() => {
  if (!endSkillMode.value) return false
  if (endSkillMode.value === 'KUANGFENG') return endSkillTargets.value.length === 1
  return endSkillTargets.value.length >= 1
    && endSkillTargets.value.length <= (me.value?.starCount || 0)
})
const canPair = computed(
  () => canPlayNow.value && (me.value?.equips || []).some((e) => e.type === 'ZHANGBA')
)
/** 手里选中普通【杀】且装备了朱雀羽扇时，可以切换成火【杀】 */
const canFan = computed(
  () =>
    canPlayNow.value &&
    !pairMode.value &&
    selectedCard.value?.type === 'SHA' &&
    (me.value?.equips || []).some((e) => e.type === 'ZHUQUE')
)
/** 借刀杀人的响应：装备朱雀羽扇，且待选牌里有普通【杀】 */
const canFireRespond = computed(() => {
  if (!pending.value?.yours || pending.value.type !== 'JIEDA') return false
  if (!(me.value?.equips || []).some((e) => e.type === 'ZHUQUE')) return false
  const hand = state.value?.hand || []
  return (pending.value.options || []).some((id) => hand.some((c) => c.id === id && c.type === 'SHA'))
})
/** 铁索连环最多横置 2 人；方天画戟用最后一张手牌当杀可指定至多 3 个目标 */
const maxTargets = computed(() => {
  if (pairMode.value || !selectedCard.value) return 1
  if (selectedCard.value.type === 'TIEXUO') return 2
  if (selectedCard.value.type === 'JIEDA') return 2
  if (!SHA_TYPES.includes(selectedCard.value.type)) return 1
  const hasFangtian = (me.value?.equips || []).some((e) => e.type === 'FANGTIAN')
  const onlyOne = (state.value?.hand || []).length === 1
  return hasFangtian && onlyOne ? 3 : 1
})
/** 当前武器攻击范围（没装备武器按 1 算，诸葛连弩也是 1） */
const weaponRange = computed(() => {
  const w = (me.value?.equips || []).find((e) => e.category === 'WEAPON')
  return w ? w.range || 1 : 1
})
/** 任意两名角色之间的距离（座位环 + 双方坐骑修正，与后端算法一致） */
function distanceBetween(a, b) {
  const n = state.value?.players?.length || 0
  if (n <= 1) return 1
  const diff = Math.abs(a.seat - b.seat)
  const raw = Math.min(diff, n - diff)
  const plus = (b.equips || []).some((e) => e.category === 'PLUS_HORSE') ? 1 : 0
  const minus = (a.equips || []).some((e) => e.category === 'MINUS_HORSE') ? 1 : 0
  return Math.max(1, raw + plus - minus)
}
/** 某角色的武器攻击范围（空手按 1 算） */
function weaponRangeOf(p) {
  const w = (p.equips || []).find((e) => e.category === 'WEAPON')
  return w ? w.range || 1 : 1
}
const needTarget = computed(() => {
  if (pairMode.value) return true
  return !!selectedCard.value && TARGET_TYPES.includes(selectedCard.value.type)
})
/** 铁索连环：可以直接重铸（弃置自己，摸 1 张） */
const canRecast = computed(
  () => canPlayNow.value && selectedCard.value?.type === 'TIEXUO' && !pairMode.value
)
const canUse = computed(() => {
  if (!canPlayNow.value) return false
  if (pairMode.value) {
    return pairCards.value.length === 2 && selectedTargets.value.length >= 1
  }
  if (!selectedCard.value) return false
  if (needTarget.value) {
    const min = selectedCard.value.type === 'JIEDA' ? 2 : 1
    return selectedTargets.value.length >= min &&
      selectedTargets.value.length <= maxTargets.value
  }
  return true
})

const canLiang = computed(() => !!state.value?.canLiang)
/** 能接宝物的人：活着、不是自己、宝物栏为空且没有残留粮牌 */
const liangTargets = computed(() =>
  (state.value?.players || []).filter(
    (p) => p.alive && p.seat !== state.value?.mySeat
      && !(p.equips || []).some((e) => e.category === 'TREASURE')
      && !(p.liangCount > 0)
  )
)

const mySkill = computed(() => me.value?.skill || null)
/** 我的全部技能（神·赵云有两个）；老数据只有单个 skillCn 时兜底 */
const hasXingtu = computed(
  () => (me.value?.skills || []).some((s) => s.name === 'XINGTU')
)
const mySkills = computed(() => {
  const list = me.value?.skills
  if (list && list.length) return list
  return me.value?.skillCn
    ? [{ name: me.value.skill, cn: me.value.skillCn, desc: me.value.skillDesc, kind: me.value.skillKind }]
    : []
})
/** 候选武将的技能：优先用后端给的 skills，兜底单技能字段 */
function candSkills(c) {
  if (c.skills && c.skills.length) return c.skills
  return c.skillCn ? [{ name: c.skill, cn: c.skillCn, desc: c.skillDesc, kind: c.skillKind }] : []
}
function kindCn(kind, name) {
  // 【破军】是需要玩家选择是否发动的触发技，不能笼统显示为锁定技
  if (name === 'POJUN' || name === 'CONGJIAN' || name === 'KUANGGU') return '触发技'
  if (name === 'XIONGLUAN' || name === 'QIMOU') return '限定技'
  if (name === 'ZAOXIAN') return '觉醒技'
  if (name === 'JUZHAN' || name === 'GUANGU') return '转换技'
  if (name === 'SHI_TUNTIAN') return '蓄力技'
  if (name === 'DAOJIE' || name === 'ZHONGLIU') return '宗族技·锁定技'
  if (name === 'BAOZU') return '宗族技·限定技'
  if (name === 'SHENJUN') return '触发技'
  if (name === 'XUEYI') return '主公技·锁定技'
  if (name === 'SONGWEI') return '主公技'
  return { ACTIVE: '主动技', CONVERT: '转化技', PASSIVE: '锁定技' }[kind] || ''
}
const skillRule = computed(() => (mySkill.value ? SKILL_RULES[mySkill.value] || null : null))
const isLonghun = computed(() => mySkill.value === 'LONGHUN')
/** 龙魂选中的那张牌的花色 */
const skillCardSuit = computed(() => {
  if (!skillCards.value.length) return ''
  const c = (state.value?.hand || []).find((x) => x.id === skillCards.value[0])
  return c ? c.suit : ''
})
/** 本次需要选几个目标：龙魂红桃不用选、方块选 1 个 */
const skillTargetNeed = computed(() => {
  if (isLonghun.value) return skillCardSuit.value === '♦' ? 1 : 0
  return skillRule.value ? skillRule.value.targets : 0
})
/** 技能目标不合法时直接不可点（如结姻：已受伤的男性角色） */
function skillSeatBlock(r, p) {
  if (!r || !r.targetFilter) return false
  if (r.targetFilter === 'maleWounded') {
    return p.gender !== 'M' || (p.hp ?? 0) >= (p.maxHp ?? 0);
  }
  // 青囊：只能选已受伤的角色（可以是自己，由 allowSelf 放行）
  if (r.targetFilter === 'wounded') {
    return (p.hp ?? 0) >= (p.maxHp ?? 0);
  }
  // 强袭：只能打自己攻击范围内的其他角色
  if (r.targetFilter === 'attackRange') {
    return !p.inAttackRange;
  }
  // 挑衅：目标的攻击范围内必须含有自己
  if (r.targetFilter === 'tiaoxin') {
    return !p.tiaoxinInRange;
  }
  // 驱虎：只能选体力值大于自己的角色
  if (r.targetFilter === 'higherHp') {
    return (p.hp ?? 0) <= (me.value?.hp ?? 0);
  }
  // 断粮：距离 1 以内，或目标手牌数 ≥ 你的手牌数（此时无距离限制）
  if (r.targetFilter === 'bingliang') {
    if ((p.judges || []).some((c) => c.type === 'BINGLIANG')) return true;
    const handOk = (p.handCount || 0) >= (me.value?.handCount || 0);
    return !handOk && (p.distance ?? 9) > 1;
  }
  return false
}
const canUseSkill = computed(() => {
  if (!canPlayNow.value) return false
  if (mySkill.value === 'LIANHUAN') return true
  if (mySkill.value === 'JIXI') return (me.value?.tianCount || 0) > 0
  if (mySkill.value === 'SHUANGXIONG') return !!me.value?.shuangxiongActive && !me.value?.shuangxiongUsed
  if (mySkill.value === 'SHI_TUNTIAN') {
    return !me.value?.shiTuntianUsed && (me.value?.shiCharge || 0) > 0
  }
  if (mySkill.value === 'ZHIJIAN') return shiHandEquipments.value.length > 0
  if (mySkill.value === 'LIESHI') return !me.value?.lieshiUsed
  if (mySkill.value === 'GUHUO') return (state.value?.hand || []).length > 0
  if (mySkill.value === 'GUANGU') return !me.value?.guanguUsed
  if (mySkill.value === 'BOLONG') return !me.value?.bolongUsed
  if (!skillRule.value) return false
  if (!ONE_SHOT_SKILLS.includes(mySkill.value)) return true
  const used = mySkill.value === 'XIONGLUAN' ? me.value?.xiongluanUsed
    : mySkill.value === 'LUANWU' ? me.value?.luanwuUsed
    : mySkill.value === 'QIMOU' ? me.value?.qimouUsed
    : mySkill.value === 'QUHU' ? me.value?.quhuUsed
    : mySkill.value === 'TIANYI' ? me.value?.tianyiUsed
    : mySkill.value === 'TIAOXIN' ? me.value?.tiaoxinUsed
    : mySkill.value === 'DIMENG' ? me.value?.dimengUsed
    : me.value?.skillUsed
  return !used
})
const skillReady = computed(() => {
  const r = skillRule.value
  if (!r) return false
  if (skillCards.value.length < r.cards[0] || skillCards.value.length > r.cards[1]) return false
  // 龙魂：梅花 / 黑桃只能响应时打出
  if (isLonghun.value && (skillCardSuit.value === '♣' || skillCardSuit.value === '♠')) return false
  return skillTargets.value.length === skillTargetNeed.value
})
const skillLabel = computed(() => {
  const r = skillRule.value
  if (!r) return ''
  if (skillCards.value.length < r.cards[0]) {
    if (r.cards[0] > 1) return `请选择至少 ${r.cards[0]} 张牌（${skillCards.value.length}/${r.cards[0]}）`
    return r.cards[1] === 1 ? '请选择 1 张手牌' : '请选择手牌'
  }
  if (isLonghun.value) {
    if (skillCardSuit.value === '♣' || skillCardSuit.value === '♠') return '这张只能在响应时打出'
    if (skillCardSuit.value === '♥') return '发动【龙魂】当【桃】'
    if (skillCardSuit.value === '♦') {
      return skillTargets.value.length ? '发动【龙魂】当火【杀】' : '请选择【杀】的目标'
    }
  }
  if (r.targets === 2 && skillTargets.value.length < 2) {
    return `请选择 2 名目标（${skillTargets.value.length}/2）`
  }
  if (r.targets === 1 && skillTargets.value.length === 0) return '请选择目标'
  return `发动【${r.label}】`
})

const useLabel = computed(() => {
  if (pairMode.value) {
    if (pairCards.value.length < 2) return `丈八蛇矛：选 2 张（${pairCards.value.length}/2）`
    if (!selectedTargets.value.length) return '请选择目标'
    return '使用【杀】· 丈八蛇矛'
  }
  if (!selectedCard.value) return '请选择手牌'
  if (selectedCard.value.type === 'JIEDA') {
    if (selectedTargets.value.length === 0) return '请选择持刀者'
    if (selectedTargets.value.length === 1) return '请选择被【杀】的目标 (1/2)'
    return '使用【借刀杀人】'
  }
  if (fanMode.value) {
    return selectedTargets.value.length ? '使用【火杀】· 朱雀羽扇' : '请选择目标'
  }
  if (needTarget.value && selectedTargets.value.length === 0) return '请选择目标'
  if (needTarget.value && maxTargets.value > 1) {
    return `使用【${selectedCard.value.typeCn}】(${selectedTargets.value.length}/${maxTargets.value})`
  }
  return `使用【${selectedCard.value.typeCn}】`
})

const tip = computed(() => {
  const s = state.value
  if (!s) return ''
  if (s.status === 'FINISHED') return `对局结束：${s.winner} 获胜`
  if (pending.value) {
    if (pending.value.yours) return pending.value.prompt || '请做出响应'
    if (pending.value.type === 'NULLIFY') {
      return '等待有无懈可击的玩家行动……'
    }
    return `等待【${seatName(pending.value.seat)}】响应……`
  }
  if (liangMode.value) {
    return liangCard.value
      ? '补粮：已选一张手牌，点「粮留在我这」扣下，或点「寄宝给 X」把木牛流马连同全部粮一起转移'
      : '补粮：先点一张手牌。粮不算手牌（躲拆顺、不占弃牌上限），但仍能像手牌一样使用或打出'
  }
  if (skillMode.value && skillRule.value) {
    return `【${skillRule.value.label}】${skillRule.value.hint}`
  }
  if (endPhaseWaiting.value) {
    return endSkillMode.value === 'KUANGFENG'
      ? '【狂风】选择 1 名角色：其直到你的下回合开始前受到的火焰伤害 +1'
      : endSkillMode.value === 'DAWU'
        ? '【大雾】选择等量角色：其直到你的下回合开始前受到的非雷电伤害被防止'
        : '结束阶段：可发动【狂风】/【大雾】，或点击「结束回合」'
  }
  if (myTurn.value) {
    if (s.phase === 'PLAY') {
      if (selectedCard.value && (s.liang || []).some((c) => c.id === selectedCard.value.id)) {
        return `【${selectedCard.value.typeCn}】是木牛流马下的粮：照常使用即可，不会算进手牌数`
      }
      if (selectedCard.value?.type === 'DASHANDIAN') {
        return '【大闪电】放进自己的判定区：轮到判定的人只有摸到黑桃 9 才被劈 8 点雷伤，否则传给下一名角色'
      }
      if (selectedCard.value?.type === 'MUNIU') {
        return '【木牛流马】装进宝物栏，之后每回合可用「补粮」把手牌扣在它下面'
      }
      if (selectedCard.value?.type === 'TIEXUO') {
        return '【铁索连环】选 1-2 名角色横置 / 重置（可以点自己），也可直接「重铸」'
      }
      if (selectedCard.value?.type === 'JIEDA') {
        return selectedTargets.value.length === 0
          ? '【借刀杀人】先点一名装备区里有武器的其他角色（持刀者）'
          : '再点一名持刀者攻击范围内的角色（可以点自己）；他不出【杀】就把武器交给你'
      }
      if (SHA_TYPES.includes(selectedCard.value?.type)) {
        return `【${selectedCard.value.typeCn}】只能打攻击范围内的角色（当前武器范围 ${weaponRange.value}，「打不到」的人点不了）`
      }
      return '轮到你出牌'
    }
    if (s.phase === 'DISCARD') return '请弃牌'
    return '结算中……'
  }
  return `等待【${seatName(s.currentSeat)}】行动……`
})

function seatName(seat) {
  return state.value?.players.find((p) => p.seat === seat)?.name || '?'
}

/** 势力 → 配色 class（魏蓝、蜀红、吴绿、群褐、神金） */
const KINGDOM_CLASS = { 魏: 'wei', 蜀: 'shu', 吴: 'wu', 群: 'qun', 神: 'shen', 妖: 'yao' }
function kClass(k) {
  return KINGDOM_CLASS[k] || 'qun'
}

const EQUIP_MAP = { 1: 'WEAPON', 2: 'ARMOR', 3: 'PLUS_HORSE', 4: 'MINUS_HORSE', 5: 'TREASURE' }
const EQUIP_NAME = { 1: '武器', 2: '防具', 3: '＋１马', 4: '－１马', 5: '宝物' }

function equipFilled(slot) {
  return (me.value?.equips || []).some((e) => e.category === EQUIP_MAP[slot])
}

/** 当前装备槽里的牌对象（空槽为 null） */
function equipCardAt(slot) {
  return (me.value?.equips || []).find((e) => e.category === EQUIP_MAP[slot]) || null
}

/** 可点选的装备槽：制衡选牌，或曹仁【解围】把装备当【无懈可击】 */
function equipPickable(slot) {
  const c = equipCardAt(slot)
  if (!c) return false
  if (skillMode.value && (mySkill.value === 'ZHIENG' || mySkill.value === 'JUECHI')) return true
  // 强袭：装备区里的武器也可以作为弃置代价
  if (skillMode.value && mySkill.value === 'QIANGXI' && c.category === 'WEAPON') return true
  return isRespondMode.value && pending.value?.type === 'NULLIFY'
    && (pending.value.options || []).includes(c.id)
}

function equipPickHint(slot) {
  if (isRespondMode.value && pending.value?.type === 'NULLIFY') {
    return '点击打出这张装备，当作【无懈可击】'
  }
  return skillMode.value && mySkill.value === 'JUECHI'
    ? '点击选中这张装备一起发动【爵制】'
    : skillMode.value && mySkill.value === 'QIANGXI'
      ? '点击弃置这张武器牌，发动【强袭】'
      : '点击选中这张装备一起制衡'
}

function equipPicked(slot) {
  const c = equipCardAt(slot)
  return !!c && skillCards.value.includes(c.id)
}

function onEquipClick(slot) {
  const c = equipCardAt(slot)
  if (!c) return
  if (isRespondMode.value && pending.value?.type === 'NULLIFY'
      && (pending.value.options || []).includes(c.id)) {
    doRespond(c.id, null, false)
    return
  }
  if (!(skillMode.value && (mySkill.value === 'ZHIENG' || mySkill.value === 'JUECHI'
      || mySkill.value === 'QIANGXI'))) return
  if (mySkill.value === 'QIANGXI' && c.category !== 'WEAPON') return
  const i = skillCards.value.indexOf(c.id)
  if (i >= 0) {
    skillCards.value.splice(i, 1)
    return
  }
  if (mySkill.value === 'QIANGXI') {
    skillCards.value = [c.id]
    return
  }
  if (skillCards.value.length >= 99) return
  skillCards.value.push(c.id)
}

function equipLabel(slot) {
  const found = (me.value?.equips || []).find((e) => e.category === EQUIP_MAP[slot])
  if (found) return slot === 5 ? `${found.typeCn}·粮${me.value?.liangCount || 0}` : found.typeCn
  return EQUIP_NAME[slot]
}

/** 已装备的牌悬停显示描述（空槽不显示） */
function equipDesc(slot) {
  const found = (me.value?.equips || []).find((e) => e.category === EQUIP_MAP[slot])
  return found ? found.desc || undefined : undefined
}

/**
 * 选中的牌对该座位「为什么不能点」，返回空串表示没有额外限制。
 * 这里拦一遍，是为了避免点了以后才吃后端一句「目标不在攻击范围内」。
 */
function seatBlock(p) {
  const t = selectedCard.value?.type
  if (!t || !p.alive) return ''
  if (t === 'JIEDA') {
    if (selectedTargets.value.length === 0) {
      if (p.seat === state.value?.mySeat) return '借刀杀人不能把自己当作持刀者'
      if (!(p.equips || []).some((e) => e.category === 'WEAPON')) {
        return `【${p.name}】装备区里没有武器牌，不能成为借刀杀人的目标`
      }
      return ''
    }
    const holder = state.value?.players.find((x) => x.seat === selectedTargets.value[0])
    if (!holder) return ''
    if (p.seat === holder.seat) return '持刀者与被【杀】的目标不能是同一名角色'
    const d = distanceBetween(holder, p)
    const r = weaponRangeOf(holder)
    if (d > r) return `【${p.name}】不在【${holder.name}】的攻击范围内（距离 ${d}，武器范围 ${r}）`
    if (p.skill === 'KONGCHENG' && (p.handCount || 0) === 0) {
      return `【${p.name}】空城：没有手牌，不能成为【杀】的目标`
    }
    return ''
  }
  const shaLike = SHA_TYPES.includes(t)
  const duel = t === 'JUEDOU'
  const wushenHeartSha = SHA_TYPES.includes(t) && selectedCard.value?.suit === '♥'
    && mySkill.value === 'WUSHEN'
  if (shaLike) {
    if (!wushenHeartSha && !p.inAttackRange) {
      return `与【${p.name}】距离 ${p.distance}，超出当前武器的攻击范围`
    }
  }
  if ((shaLike || duel) && p.skill === 'KONGCHENG' && (p.handCount || 0) === 0) {
    return `【${p.name}】空城：没有手牌，不能被【杀】/【决斗】指定`
  }
  const qianxun = p.skill === 'QIANXUN'
    || (p.skills || []).some((sk) => sk.name === 'QIANXUN')
  if (qianxun && (t === 'SHUNSHOU' || t === 'LEIBU')) {
    return `【${p.name}】谦逊：不能成为【${selectedCard.value.typeCn}】的目标`
  }
  if (t === 'SHUNSHOU' || t === 'BINGLIANG') {
    if (p.distance > 1) return `【${selectedCard.value.typeCn}】只能对距离 1 以内的角色使用`
  }
  if ((t === 'GUOHE' || t === 'SHUNSHOU') && (p.handCount || 0) === 0
      && !(p.equips || []).length && !(p.judges || []).length) {
    return `【${p.name}】已经没有牌可以${t === 'GUOHE' ? '拆' : '拿'}了`
  }
  if (t === 'HUOGONG' && (p.handCount || 0) === 0) return '【火攻】只能对有手牌的角色使用'
  if ((t === 'LEIBU' || t === 'BINGLIANG')
      && (p.judges || []).some((c) => c.type === t)) {
    return `【${p.name}】判定区已有【${selectedCard.value.typeCn}】`
  }
  // 贾诩【帷幕】：黑色锦囊牌不能以他为目标（黑色延时锦囊同样不行）
  const weimu = p.skill === 'WEIMU' || (p.skills || []).some((sk) => sk.name === 'WEIMU')
  if (weimu && selectedCard.value?.red === false && TRICK_TYPES.includes(t)) {
    return `【${p.name}】帷幕：不能被选择为黑色锦囊牌的目标`
  }
  return ''
}

function seatSelectable(p) {
  if (isWatcher) return false
  if (endSkillMode.value) return !!p.alive
  if (skillMode.value) {
    const r = skillRule.value
    // 青囊这类技能可以对自己使用
    const selfOk = !!r && r.allowSelf && p.seat === state.value?.mySeat
    return !!r && skillTargetNeed.value > 0 && p.alive
      && (selfOk || p.seat !== state.value?.mySeat)
      && !skillSeatBlock(r, p)
  }
  if (selectedCard.value?.type === 'JIEDA' && selectedTargets.value.length >= 2) {
    return selectedTargets.value.includes(p.seat)
  }
  const selfOk = selectedCard.value?.type === 'TIEXUO'
    || (selectedCard.value?.type === 'JIEDA' && selectedTargets.value.length === 1)
  if (!needTarget.value || !p.alive) return false
  if (!selfOk && p.seat === state.value?.mySeat) return false
  return !seatBlock(p)
}

function isDisabled(card) {
  if (isPojunMode.value) return true
  if (isDuanmaiMode.value || isFenjiMode.value) return true
  if (skillMode.value) {
    const r = skillRule.value
    if (!r) return true
    if (r.filter === 'red') return !card.red
    if (r.filter === 'diamond') return card.suit !== '♦'
    if (r.filter === 'shan') return card.type !== 'SHAN'
    if (r.filter === 'black') return !!card.red
    if (r.filter === 'heart') return card.suit !== '♥'
    if (r.filter === 'spade') return card.suit !== '♠'
    if (r.filter === 'shuangxiong') {
      return !me.value?.shuangxiongActive || (!!card.red === !!me.value?.shuangxiongRed)
    }
    // 强袭：手牌里只有武器牌能作为弃置代价
    if (r.filter === 'weapon') return card.category !== 'WEAPON'
    // 龙魂：出牌阶段只有红桃（桃）、方块（火杀）能用
    if (r.filter === 'longhun') return card.suit !== '♥' && card.suit !== '♦'
    // 乱击：第二张必须与第一张花色相同
    if (r.filter === 'luanji') {
      if (skillCards.value.includes(card.id)) return false
      if (skillCards.value.length !== 1) return false
      const first = (state.value?.hand || []).find((x) => x.id === skillCards.value[0])
      return !!first && first.suit !== card.suit
    }
    // 断粮：黑色基本牌或装备牌
    if (r.filter === 'blackBasicOrEquip') {
      const isEquip = ['WEAPON', 'ARMOR', 'PLUS_HORSE', 'MINUS_HORSE', 'TREASURE']
        .includes(card.category)
      return card.red || !(card.category === 'BASIC' || isEquip)
    }
    if (r.cards[1] === 0) return true
    return false
  }
  if (isRespondMode.value) return !pending.value.options.includes(card.id)
  if (isDiscardMode.value || isGuanshiMode.value) return false
  if (pairMode.value) return false
  // 武神：红桃非【杀】牌在出牌阶段只能通过武神当【杀】使用
  if (canPlayNow.value && mySkill.value === 'WUSHEN'
      && card.suit === '♥' && !SHA_TYPES.includes(card.type)) return true
  return !canPlayNow.value
}

/** 响应询问里能直接打出的牌：给一圈金光，免得看不出「这次又轮到我了」 */
function respondGlow(card) {
  return !!(isRespondMode.value && pending.value.options.includes(card.id))
}

// ---------------- 交互 ----------------

function enterSkill() {
  if (!canUseSkill.value) return
  if (mySkill.value === 'QIMOU') {
    qimouMode.value = true
    skillMode.value = false
    return
  }
  if (mySkill.value === 'GUHUO') {
    enterGuhuo()
    return
  }
  if (mySkill.value === 'LIANHUAN') {
    enterLianhuan()
    return
  }
  if (mySkill.value === 'JIXI') {
    openJixi()
    return
  }
  if (mySkill.value === 'JIJIANG') {
    openJijiang()
    return
  }
  if (mySkill.value === 'SHI_TUNTIAN') {
    openShiTuntian()
    return
  }
  if (mySkill.value === 'ZHIJIAN') {
    openZhijian()
    return
  }
  if (mySkill.value === 'LIESHI') {
    openLieshi()
    return
  }
  if (mySkill.value === 'GUANGU') {
    openGuangu()
    return
  }
  if (mySkill.value === 'BOLONG') {
    openBolong()
    return
  }
  skillMode.value = true
  skillCards.value = []
  skillTargets.value = []
  selectedCard.value = null
  selectedTargets.value = []
  pairMode.value = false
  pairCards.value = []
  fanMode.value = false
}

function cancelSkill() {
  skillMode.value = false
  skillCards.value = []
  skillTargets.value = []
}

async function confirmSkill() {
  if (!skillReady.value) return
  if (mySkill.value === 'XIONGLUAN') {
    try {
      await ElMessageBox.confirm(
        '【雄乱】是限定技：会废除你的判定区和装备区（其中的牌全部弃置），本局不能再恢复。确定发动吗？',
        '发动【雄乱】',
        { confirmButtonText: '确定发动', cancelButtonText: '再想想', type: 'warning' }
      )
    } catch (e) {
      return
    }
  }
  const body = {
    playerId,
    skill: mySkill.value,
    cardIds: [...skillCards.value],
    targets: [...skillTargets.value]
  }
  await guard(() => useSkill(roomId, body))
  cancelSkill()
}

// ---------------- 界·魏延：奇谋 ----------------

const qimouOptions = computed(() => {
  const hp = me.value?.hp || 0
  return Array.from({ length: Math.max(0, hp) }, (_, i) => i + 1)
})

async function doQimou(x) {
  await guard(() => useSkill(roomId, {
    playerId, skill: 'QIMOU', cardIds: [], targets: [], amount: x
  }))
  qimouMode.value = false
}

function cancelQimou() {
  qimouMode.value = false
}

// ---------------- 神·诸葛亮：七星 ----------------

function toggleQixingHand(id) {
  const i = qixingHand.value.indexOf(id)
  if (i >= 0) {
    qixingHand.value.splice(i, 1)
    return
  }
  if (qixingHand.value.length >= starMax.value) {
    ElMessage.warning(isQixingInit.value ? '起始手牌只能选择 4 张' : `最多替换 ${starMax.value} 张`)
    return
  }
  qixingHand.value.push(id)
}

function toggleQixingStar(id) {
  const i = qixingStars.value.indexOf(id)
  if (i >= 0) {
    qixingStars.value.splice(i, 1)
    return
  }
  if (qixingStars.value.length >= starMax.value) {
    ElMessage.warning(`最多替换 ${starMax.value} 张【星】`)
    return
  }
  qixingStars.value.push(id)
}

async function confirmQixing() {
  if (!starReady.value) return
  try {
    if (isQixingInit.value) {
      const res = await qixingInit(roomId, { playerId, cardIds: [...qixingHand.value] })
      applyState(res)
    } else {
      const res = await qixingReplace(roomId, {
        playerId,
        cardIds: [...qixingHand.value],
        starIds: [...qixingStars.value]
      })
      applyState(res)
    }
    qixingHand.value = []
    qixingStars.value = []
  } catch (e) {
    ElMessage.error(e.message || '七星操作失败')
  }
}

async function skipQixing() {
  if (!isQixingReplace.value) return
  try {
    const res = await qixingReplace(roomId, { playerId, cardIds: [], starIds: [] })
    applyState(res)
    qixingHand.value = []
    qixingStars.value = []
  } catch (e) {
    ElMessage.error(e.message || '跳过七星失败')
  }
}

// ---------------- 神·吕蒙：涉猎 / 攻心 ----------------

function toggleShelieCard(card) {
  const i = shelieSelected.value.indexOf(card.id)
  if (i >= 0) {
    shelieSelected.value.splice(i, 1)
    return
  }
  if (shelieSelected.value.some((id) => {
    const selected = shelieCards.value.find((c) => c.id === id)
    return selected && selected.suit === card.suit
  })) {
    ElMessage.warning('每种花色最多选择 1 张牌')
    return
  }
  shelieSelected.value.push(card.id)
}

async function confirmShelie() {
  if (!shelieSelected.value.length) return
  try {
    const res = await shelie(roomId, { playerId, cardIds: [...shelieSelected.value] })
    applyState(res)
    shelieSelected.value = []
  } catch (e) {
    ElMessage.error(e.message || '涉猎选牌失败')
  }
}

async function skipShelie() {
  try {
    const res = await shelie(roomId, { playerId, cardIds: [] })
    applyState(res)
    shelieSelected.value = []
  } catch (e) {
    ElMessage.error(e.message || '取消涉猎失败')
  }
}

function toggleGongxinCard(card) {
  if (!gongxinHeartIds.value.has(card.id)) {
    ElMessage.warning('攻心只能展示红桃手牌')
    return
  }
  gongxinCard.value = gongxinCard.value === card.id ? null : card.id
}

async function resolveGongxin(choice) {
  if (choice !== 'GIVE_UP' && !gongxinCard.value) {
    ElMessage.warning('请先选择一张红桃手牌')
    return
  }
  try {
    const res = await gongxin(roomId, {
      playerId,
      cardId: choice === 'GIVE_UP' ? null : gongxinCard.value,
      choice
    })
    applyState(res)
    gongxinCard.value = null
  } catch (e) {
    ElMessage.error(e.message || '攻心操作失败')
  }
}

// ---------------- 神·诸葛亮：结束阶段狂风 / 大雾 ----------------

function enterEndSkill(name) {
  if (!endPhaseWaiting.value) return
  if (name === 'KUANGFENG' && !canKuangfeng.value) return
  if (name === 'DAWU' && !canDawu.value) return
  endSkillMode.value = name
  endSkillTargets.value = []
}

function cancelEndSkill() {
  endSkillMode.value = ''
  endSkillTargets.value = []
}

async function confirmEndSkill() {
  if (!endSkillReady.value) return
  try {
    const res = await useSkill(roomId, {
      playerId,
      skill: endSkillMode.value,
      cardIds: [],
      targets: [...endSkillTargets.value]
    })
    applyState(res)
    cancelEndSkill()
  } catch (e) {
    ElMessage.error(e.message || '技能发动失败')
  }
}

async function doEndPhase() {
  try {
    const res = await endPhase(roomId, { playerId })
    applyState(res)
    cancelEndSkill()
  } catch (e) {
    ElMessage.error(e.message || '结束回合失败')
  }
}

function togglePair() {
  pairMode.value = !pairMode.value
  pairCards.value = []
  selectedCard.value = null
  selectedTargets.value = []
  fanMode.value = false
}

function toggleFan() {
  fanMode.value = !fanMode.value
}

function onCardClick(card) {
  if (isStarMode.value) return
  if (liangMode.value) {
    if (liangCard.value === card.id) {
      liangCard.value = null
      return
    }
    liangCard.value = card.id
    return
  }
  if (skillMode.value) {
    const r = skillRule.value
    if (!r) return
    const i = skillCards.value.indexOf(card.id)
    if (i >= 0) {
      skillCards.value.splice(i, 1)
      return
    }
    if (r.filter === 'red' && !card.red) {
      ElMessage.warning('【武圣】只能选择红色牌')
      return
    }
    if (r.filter === 'diamond' && card.suit !== '♦') {
      ElMessage.warning('【国色】只能选择方块牌')
      return
    }
    if (r.filter === 'heart' && card.suit !== '♥') {
      ElMessage.warning('【武神】只能选择红桃手牌')
      return
    }
    if (r.filter === 'shan' && card.type !== 'SHAN') {
      ElMessage.warning('【龙胆】只能选择【闪】当【杀】使用')
      return
    }
    if (r.filter === 'black' && card.red) {
      ElMessage.warning('【奇袭】只能选择黑色牌')
      return
    }
    if (r.filter === 'spade' && card.suit !== '♠') {
      ElMessage.warning('【酒池】只能选择黑桃手牌')
      return
    }
    if (r.filter === 'shuangxiong') {
      if (!me.value?.shuangxiongActive) {
        ElMessage.warning('【双雄】本回合尚未发动')
        return
      }
      if (!!card.red === !!me.value?.shuangxiongRed) {
        ElMessage.warning('【双雄】只能选择与判定牌颜色不同的手牌')
        return
      }
    }
    if (r.filter === 'weapon' && card.category !== 'WEAPON') {
      ElMessage.warning('【强袭】只能弃置武器牌；也可以不选牌，直接失去 1 点体力发动')
      return
    }
    if (r.filter === 'longhun' && card.suit !== '♥' && card.suit !== '♦') {
      ElMessage.warning('【龙魂】梅花当【闪】、黑桃当【无懈可击】，只能在响应时打出；出牌阶段可用红桃当【桃】、方块当火【杀】')
      return
    }
    if (r.filter === 'luanji') {
      const first = (state.value?.hand || []).find((x) => x.id === skillCards.value[0])
      if (first && first.suit !== card.suit) {
        ElMessage.warning('【乱击】需要两张花色相同的手牌')
        return
      }
    }
    if (r.filter === 'blackBasicOrEquip') {
      const isEquip = ['WEAPON', 'ARMOR', 'PLUS_HORSE', 'MINUS_HORSE', 'TREASURE'].includes(card.category)
      if (card.red || !(card.category === 'BASIC' || isEquip)) {
        ElMessage.warning('【断粮】只能选择黑色基本牌或装备牌')
        return
      }
    }
    if (r.cards[1] === 0) {
      ElMessage.warning('【' + r.label + '】不需要选择手牌')
      return
    }
    if (skillCards.value.length >= r.cards[1]) {
      if (r.cards[1] === 1) {
        skillCards.value = [card.id]
        if (r.filter === 'longhun') skillTargets.value = []
      } else {
        ElMessage.warning(`最多选择 ${r.cards[1]} 张手牌`)
      }
      return
    }
    skillCards.value.push(card.id)
    // 龙魂换牌后目标数会变（红桃不用选目标），先清掉已选目标
    if (r.filter === 'longhun') skillTargets.value = []
    return
  }
  // 天香 / 流离 / 鬼道有自己的面板：点底部手牌等同于在面板里选这张牌
  if (isTianxiangMode.value) {
    if (!(pending.value.options || []).includes(card.id)) {
      ElMessage({
        type: 'warning',
        duration: 2200,
        message: '【天香】只能弃置红桃手牌（红颜下黑桃也视为红桃）',
      })
      return
    }
    tianxiangCard.value = tianxiangCard.value === card.id ? null : card.id
    return
  }
  if (isLiuliMode.value) {
    if (!(pending.value.options || []).includes(card.id)) {
      ElMessage({ type: 'warning', duration: 2200, message: '【流离】只能选择高亮的手牌或装备' })
      return
    }
    liuliCard.value = liuliCard.value === card.id ? null : card.id
    return
  }
  if (isGuidaoMode.value) {
    if (!(pending.value.options || []).includes(card.id)) {
      ElMessage({ type: 'warning', duration: 2200, message: '这里只能选择可打出的牌来替换判定牌' })
      return
    }
    guidaoCard.value = guidaoCard.value === card.id ? null : card.id
    return
  }
  if (isRespondMode.value) {
    if (!pending.value.options.includes(card.id)) {
      ElMessage({
        type: 'warning',
        duration: 2200,
        message: '这张牌不能用于本次响应：只有高亮的那几张能打出（无懈可击问的是手里的【无懈可击】）',
      })
      return
    }
    const clicked = (state.value?.hand || []).find((c) => c.id === card.id)
    doRespond(card.id, null,
      canFireRespond.value && fireRespond.value && clicked?.type === 'SHA')
    return
  }
  if (isDiscardMode.value || isGuanshiMode.value || isFeiyangMode.value) {
    const max = (isGuanshiMode.value || isFeiyangMode.value) ? 2 : pending.value.need
    const i = selectedDiscards.value.indexOf(card.id)
    if (i >= 0) selectedDiscards.value.splice(i, 1)
    else if (selectedDiscards.value.length < max) selectedDiscards.value.push(card.id)
    return
  }
  if (!canPlayNow.value) {
    if (card.type === 'WUXIE') {
      const pd = pending.value
      ElMessage({
        type: 'warning',
        duration: 2600,
        message: pd
          ? `【无懈可击】不能主动使用：现在等【${seatName(pd.seat)}】响应；无懈链顶回到你名下时会弹「轮到你响应」`
          : '【无懈可击】不能主动使用，只能在别人使用锦囊牌、或别人打出无懈可击后被询问时打出',
      })
    }
    return
  }
  if (pairMode.value) {
    const i = pairCards.value.indexOf(card.id)
    if (i >= 0) pairCards.value.splice(i, 1)
    else if (pairCards.value.length < 2) pairCards.value.push(card.id)
    return
  }
  if (selectedCard.value?.id === card.id) {
    selectedCard.value = null
    selectedTargets.value = []
    fanMode.value = false
  } else {
    selectedCard.value = card
    selectedTargets.value = []
    fanMode.value = false
  }
}

/**
 * 双击手牌 = 选中并直接出牌（等价于「点牌 + 点出牌」）。
 * 需要指定目标的牌（杀/决斗/顺手等）只完成选中，等点完目标再出。
 */
async function onCardDblClick(card) {
  if (!canPlayNow.value || pairMode.value || skillMode.value) return
  if (isRespondMode.value || isDiscardMode.value || isGuanshiMode.value) return
  if (isDisabled(card)) return
  if (selectedCard.value?.id !== card.id) {
    selectedCard.value = card
    selectedTargets.value = []
    fanMode.value = false
  }
  if (!canUse.value) return
  await doPlay()
}

function onSeatSelect(seat) {
  if (endSkillMode.value) {
    const max = endSkillMode.value === 'KUANGFENG' ? 1 : (me.value?.starCount || 0)
    const i = endSkillTargets.value.indexOf(seat)
    if (i >= 0) {
      endSkillTargets.value.splice(i, 1)
      return
    }
    if (endSkillTargets.value.length >= max) {
      if (max === 1) endSkillTargets.value = [seat]
      else ElMessage.warning(`最多选择 ${max} 名角色（等于可用【星】数）`)
      return
    }
    endSkillTargets.value.push(seat)
    return
  }
  if (skillMode.value) {
    const r = skillRule.value
    if (!r || r.targets === 0) return
    // 青囊这类技能可以选自己（allowSelf），其余主动技只点别人
    if (seat === state.value?.mySeat && !r.allowSelf) return
    const target = state.value?.players.find((x) => x.seat === seat)
    if (!target || !target.alive || skillSeatBlock(r, target)) return
    const i = skillTargets.value.indexOf(seat)
    if (i >= 0) {
      skillTargets.value.splice(i, 1)
      return
    }
    if (skillTargets.value.length >= r.targets) {
      if (r.targets === 1) skillTargets.value = [seat]
      return
    }
    skillTargets.value.push(seat)
    return
  }
  if (!needTarget.value) return
  // 多目标牌：再点一次已选中的目标就是取消；借刀取消持刀者时两名目标一起清空
  if (maxTargets.value > 1 && selectedTargets.value.includes(seat)) {
    const idx = selectedTargets.value.indexOf(seat)
    selectedTargets.value.splice(idx, 1)
    if (selectedCard.value?.type === 'JIEDA' && idx === 0) selectedTargets.value = []
    return
  }
  const me0 = state.value?.players.find((x) => x.seat === seat)
  if (me0) {
    const why = seatBlock(me0)
    if (why) {
      ElMessage({ message: why, type: 'warning', duration: 2200 })
      return
    }
  }
  if (seat === state.value?.mySeat && selectedCard.value?.type !== 'TIEXUO'
      && !(selectedCard.value?.type === 'JIEDA' && selectedTargets.value.length === 1)) return
  if (maxTargets.value > 1) {
    const i = selectedTargets.value.indexOf(seat)
    if (i >= 0) selectedTargets.value.splice(i, 1)
    else if (selectedTargets.value.length < maxTargets.value) selectedTargets.value.push(seat)
  } else {
    selectedTargets.value = [seat]
  }
}

// ---------------- 木牛流马：补粮 ----------------

function enterLiang() {
  if (!canLiang.value) return
  liangMode.value = true
  liangCard.value = null
  selectedCard.value = null
  selectedTargets.value = []
  skillMode.value = false
  pairMode.value = false
  pairCards.value = []
  fanMode.value = false
}

function cancelLiang() {
  liangMode.value = false
  liangCard.value = null
}

async function doLiang(toSeat) {
  if (!liangCard.value) return
  const body = { playerId, cardId: liangCard.value }
  if (toSeat !== null && toSeat !== undefined) body.toSeat = toSeat
  await guard(() => sendLiang(roomId, body))
  cancelLiang()
}

/** 点粮：粮能像手牌一样使用 / 打出，但不能再次扣成粮 */
function onLiangClick(card) {
  if (liangMode.value) {
    ElMessage.warning('补粮要扣一张手牌，粮本身不用再扣')
    return
  }
  onCardClick(card)
}

async function doRecast() {
  if (!canRecast.value) return
  await guard(() => recastCard(roomId, { playerId, cardId: selectedCard.value.id }))
  selectedCard.value = null
  selectedTargets.value = []
}

async function doPlay() {
  if (!canUse.value) return
  const body = { playerId, targets: selectedTargets.value }
  if (pairMode.value) {
    body.cardId = pairCards.value[0]
    body.extraCardId = pairCards.value[1]
  } else {
    body.cardId = selectedCard.value.id
    if (fanMode.value && selectedCard.value.type === 'SHA') body.asFire = true
  }
  await guard(() => playCard(roomId, body))
  selectedCard.value = null
  selectedTargets.value = []
  pairCards.value = []
  fanMode.value = false
}

async function doRespond(cardId, cardIds = null, asFire = false) {
  await guard(() =>
    respondCard(roomId, {
      playerId,
      cardId,
      cardIds,
      asFire: !!asFire,
      giveUp: cardId === null && !cardIds
    })
  )
  fireRespond.value = false
}

async function confirmGuanshi() {
  if (selectedDiscards.value.length !== 2) {
    ElMessage.warning('请选择 2 张手牌')
    return
  }
  await doRespond(null, [...selectedDiscards.value])
  selectedDiscards.value = []
}

async function doEndPlay() {
  try {
    await ElMessageBox.confirm(
      '结束后本回合不能再使用牌，将进入弃牌并轮到下一位玩家。确定结束出牌吗？',
      '结束出牌',
      { type: 'warning', confirmButtonText: '确定结束', cancelButtonText: '继续出牌' }
    )
  } catch {
    return
  }
  await guard(() => endPlay(roomId, { playerId }))
}

async function confirmDiscard() {
  if (selectedDiscards.value.length !== pending.value.need) {
    ElMessage.warning(`请选择 ${pending.value.need} 张牌`)
    return
  }
  await guard(() => discardCards(roomId, { playerId, cardIds: [...selectedDiscards.value] }))
  selectedDiscards.value = []
}

async function doStart() {
  await guard(() => startGame(roomId, { playerId }))
}

/** 等待区：房主补一名电脑玩家（真人 + 电脑最多 5 人） */
const addingBot = ref(false)
async function doAddBot() {
  addingBot.value = true
  try {
    const res = await addBot(roomId, { playerId })
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    addingBot.value = false
  }
}

async function guard(fn) {
  try {
    const res = await fn()
    applyState(res)
  } catch (e) {
    ElMessage.error(e.message)
  }
}

/** 房间被解散 / 已不存在：提示一次并退回大厅 */
function roomGone(msg) {
  running = false
  if (timer) clearTimeout(timer)
  ElMessage.error(msg)
  router.replace('/')
}

function applyState(res) {
  const body = res?.data
  if (!body) return
  if (body.code !== 0) {
    const msg = String(body.message || '')
    if (msg.includes('房间不存在') || msg.includes('已解散')) {
      roomGone(msg)
      return
    }
    ElMessage.error(msg)
    return
  }
  state.value = body.data
  if (!body.data?.pending || body.data.pending.type !== 'JIEDA') fireRespond.value = false
  const pt = body.data?.pending?.type
  if (pt !== 'QIXING_INIT' && pt !== 'QIXING_REPLACE') {
    qixingHand.value = []
    qixingStars.value = []
  }
  if (pt !== 'SHELIE') shelieSelected.value = []
  if (pt !== 'GONGXIN') gongxinCard.value = null
  if (pt !== 'GUIDAO') guidaoCard.value = null
  if (pt === 'GUANXING') {
    if (guanxingUid.value !== pending.value?.uid) {
      guanxingUid.value = pending.value?.uid
      initGuanxing()
    }
  } else if (guanxingUid.value !== null) {
    guanxingUid.value = null
    guanxingTop.value = []
    guanxingBottom.value = []
  }
  if (pt !== 'LIULI') { liuliCard.value = null; liuliTarget.value = null }
  if (pt !== 'CONGJIAN') { congjianCard.value = null; congjianTarget.value = null }
  if (pt !== null) qimouMode.value = false
  if (pt !== 'TIANXIANG') { tianxiangCard.value = null; tianxiangTarget.value = null }
  if (pt !== 'LEIJI') leijiTarget.value = null
  if (pt !== 'FANJIAN_SUIT') fjSuit.value = ''
  if (pt !== null && !canHuangtian.value) huangtianMode.value = false
  if (pt !== 'YIJI') resetYiji()
  if (pt === 'SHENSU') {
    if (shensuUid.value !== pending.value?.uid) {
      shensuUid.value = pending.value?.uid
      shensuChoices.value = []
      shensuEquipId.value = null
    }
  } else {
    shensuUid.value = null
    shensuChoices.value = []
    shensuEquipId.value = null
  }
  if (pt !== 'SHENSU_TARGET') shensuTargetSeat.value = null
  if (pt === 'JUSHOU_CHOICE') {
    if (jushouUid.value !== pending.value?.uid) {
      jushouUid.value = pending.value?.uid
      jushouOption.value = (pending.value?.options || [])[0] || 1
      jushouCardId.value = null
    }
  } else {
    jushouUid.value = null
    jushouOption.value = 1
    jushouCardId.value = null
  }
  if (pt !== 'DUANMAI') duanmaiTargetSeat.value = null
  if (pt === 'POJUN') {
    if (pojunUid.value !== pending.value?.uid) {
      pojunUid.value = pending.value?.uid
      pojunSelected.value = []
    }
  } else {
    pojunUid.value = null
    pojunSelected.value = []
  }
  if (pt === 'JIEWEI') {
    if (jieweiUid.value !== pending.value?.uid) {
      jieweiUid.value = pending.value?.uid
      jieweiDiscardId.value = null
      jieweiMoveCardId.value = null
      jieweiTargetSeat.value = null
    }
  } else {
    jieweiUid.value = null
    jieweiDiscardId.value = null
    jieweiMoveCardId.value = null
    jieweiTargetSeat.value = null
  }
  if (!body.data?.endPhaseWaiting) {
    endSkillMode.value = ''
    endSkillTargets.value = []
  }
  drainFx(body.data)
  nextTick(measureBar)
}

// 收到新的指向关系就画一组箭头，3 秒后自动消失
watch(
  () => state.value?.arrows,
  (a) => {
    if (!a || !a.id || a.id === lastArrowId) return
    lastArrowId = a.id
    nextTick(() => {
      measureBar()
      arrowGroups.value.push({ ...a })
      arrowTimers.push(
        setTimeout(() => {
          arrowGroups.value = arrowGroups.value.filter((x) => x.id !== a.id)
        }, 3000)
      )
    })
  }
)

/** 二次贝塞尔采样，用来算箭头轮廓 */
function curvePoints(p0, pc, p1, n = 36) {
  const pts = []
  for (let i = 0; i <= n; i++) {
    const t = i / n
    const mt = 1 - t
    pts.push({
      x: mt * mt * p0.x + 2 * mt * t * pc.x + t * t * p1.x,
      y: mt * mt * p0.y + 2 * mt * t * pc.y + t * t * p1.y,
    })
  }
  return pts
}

/**
 * 经典箭头：细折线杆 + 实心三角箭头。
 * 杆由「白色粗线 + 黑色细线」两层叠出来，头部是白填充黑描边的三角形。
 */
function arrowShape(p0, pc, p1, headLen = 13, headHalf = 7) {
  const pts = curvePoints(p0, pc, p1, 40)
  const lens = [0]
  for (let i = 1; i < pts.length; i++) {
    lens.push(lens[i - 1] + Math.hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y))
  }
  const total = lens[lens.length - 1]
  if (total < 2) return null
  const baseDist = Math.max(0, total - headLen)
  let hi = 0
  while (hi < lens.length - 1 && lens[hi] < baseDist) hi++
  const base = pts[hi]
  const tip = pts[pts.length - 1]

  // 头部方向 = 进入箭头前的切线
  const prev = pts[Math.max(0, hi - 1)]
  let tx = tip.x - prev.x
  let ty = tip.y - prev.y
  const len = Math.hypot(tx, ty) || 1
  tx /= len
  ty /= len
  const nx = -ty
  const ny = tx

  const fmt = (v) => v.toFixed(1)
  const line = pts.slice(0, hi + 1)
    .map((p, i) => `${i === 0 ? 'M' : 'L'} ${fmt(p.x)} ${fmt(p.y)}`)
    .join(' ')
  if (hi === 0) return null

  const head = [
    `${fmt(tip.x)},${fmt(tip.y)}`,
    `${fmt(base.x + nx * headHalf)},${fmt(base.y + ny * headHalf)}`,
    `${fmt(base.x - nx * headHalf)},${fmt(base.y - ny * headHalf)}`,
  ].join(' ')

  return { line, head }
}

const arrowShapes = computed(() => {
  const rects = seatRects.value
  const out = []
  for (const grp of arrowGroups.value) {
    const from = rects[grp.fromSeat]
    if (!from) continue
    for (const seat of grp.toSeats || []) {
      const to = rects[seat]
      if (!to || seat === grp.fromSeat) continue
      const p0 = { x: from.cx, y: from.top - 3 }
      const p1 = { x: to.cx, y: to.top - 3 }
      const dx = Math.abs(p1.x - p0.x)
      if (dx < 8) continue
      const h = Math.min(60, Math.max(18, dx * 0.12))
      const pc = { x: (p0.x + p1.x) / 2, y: Math.min(p0.y, p1.y) - h }
      const geo = arrowShape(p0, pc, p1)
      if (!geo) continue
      out.push({
        key: `${grp.id}-${seat}`,
        line: geo.line,
        head: geo.head,
        label: grp.cardCn,
        lx: pc.x,
        ly: 0.25 * p0.y + 0.5 * pc.y + 0.25 * p1.y - 7,
      })
    }
  }
  return out
})

// ---------------- 轮询 ----------------

let running = true
let timer = null

async function loop() {
  if (!running) return
  try {
    const res = await getState(roomId, playerId)
    applyState(res)
  } catch (e) {
    const msg = String(e.message || '')
    if (msg.includes('房间不存在') || msg.includes('已解散')) {
      roomGone(msg)
      return
    }
  }
  // 无懈链在天上飞时（别人正被问、或刚被顶回来）盯紧一点，别让自己那一轮询问被 1.2s 延迟吞掉
  const pd = state.value?.pending
  const chain = !!pd && pd.type === 'NULLIFY'
  timer = setTimeout(loop, chain ? 250 : 1200)
}

// ---------------- 互动道具（臭鸡蛋 / 番茄） ----------------

const fxLayer = ref(null)
const fxToast = ref('')
let fxToastTimer = null
/** 已播放过的互动 id；-1 表示还没初始化（进房时把历史记录标记为已读，不补播） */
let lastFxId = -1
const fxQueue = []
let fxRunning = false

/** 能否对这名玩家扔道具：对局中、非观战、目标存活且不是自己 */
function canInteractWith(p) {
  if (!state.value || isWatcher.value) return false
  const st = state.value.status
  if (st !== 'PLAYING' && st !== 'CHOOSING') return false
  return !!p.alive && !p.quit && p.seat !== state.value.mySeat
}

/** 从最新状态里挑出新互动，按 id 增量入队播放 */
function drainFx(data) {
  const list = data?.interactions || []
  if (!list.length) {
    if (lastFxId < 0) lastFxId = 0
    return
  }
  const maxId = list[list.length - 1].id
  if (lastFxId < 0) {
    lastFxId = maxId
    return
  }
  // 新开一局后 id 从 1 重新计数，水位比当前最大值还高说明换局了，按已读处理
  if (maxId < lastFxId) {
    lastFxId = maxId
    return
  }
  const fresh = list.filter((i) => i.id > lastFxId)
  if (!fresh.length) return
  lastFxId = maxId
  fresh.forEach((i) => fxQueue.push(i))
  runFxQueue()
}

async function runFxQueue() {
  if (fxRunning) return
  fxRunning = true
  while (fxQueue.length) {
    const it = fxQueue.shift()
    try {
      await playOneFx(it)
    } catch (e) {
      /* 动画失败不影响游戏 */
    }
    await new Promise((r) => setTimeout(r, 120))
  }
  fxRunning = false
}

function showFxToast(text) {
  fxToast.value = text
  if (fxToastTimer) clearTimeout(fxToastTimer)
  fxToastTimer = setTimeout(() => {
    fxToast.value = ''
  }, 1800)
}

/** 抛掷 → 命中溅射 → 目标卡片抖动 */
function playOneFx(it) {
  return new Promise((resolve) => {
    const layer = fxLayer.value
    const vw = window.innerWidth
    const vh = window.innerHeight
    const sx = vw / 2
    const sy = vh + 26
    let ex = vw / 2
    let ey = vh * 0.32
    const cards = document.querySelectorAll('.players-bar .pcard')
    const card = cards[it.toSeat] || null
    if (card) {
      const r = card.getBoundingClientRect()
      ex = r.left + r.width / 2
      ey = r.top + r.height / 2
    }
    showFxToast(it.text)
    if (!layer) {
      resolve()
      return
    }

    const gift = it.item === 'FLOWER'
    const el = document.createElement('div')
    el.className = 'fx-fly' + (gift ? ' fx-fly-gift' : '')
    el.textContent = gift ? '🌹' : it.item === 'TOMATO' ? '🍅' : '🥚'
    el.style.left = sx + 'px'
    el.style.top = sy + 'px'
    layer.appendChild(el)

    const midX = (sx + ex) / 2
    const midY = Math.min(sy, ey) - Math.max(170, (sy - ey) * 0.55)
    const anim = el.animate(
      gift
        ? [
            { left: sx + 'px', top: sy + 'px', transform: 'translate(-50%,-50%) rotate(-12deg) scale(0.9)', offset: 0 },
            { left: midX + 'px', top: midY + 'px', transform: 'translate(-50%,-50%) rotate(10deg) scale(1.25)', offset: 0.58 },
            { left: ex + 'px', top: ey + 'px', transform: 'translate(-50%,-50%) rotate(-6deg) scale(1)', offset: 1 }
          ]
        : [
            { left: sx + 'px', top: sy + 'px', transform: 'translate(-50%,-50%) rotate(0deg) scale(0.9)', offset: 0 },
            { left: midX + 'px', top: midY + 'px', transform: 'translate(-50%,-50%) rotate(200deg) scale(1.2)', offset: 0.58 },
            { left: ex + 'px', top: ey + 'px', transform: 'translate(-50%,-50%) rotate(380deg) scale(1)', offset: 1 }
          ],
      { duration: gift ? 760 : 640, easing: gift ? 'ease-in-out' : 'linear' }
    )
    anim.onfinish = () => {
      el.remove()
      if (gift) {
        blessFx(layer, ex, ey, it)
        if (card) {
          card.classList.add('fx-bless')
          setTimeout(() => card.classList.remove('fx-bless'), 950)
        }
        resolve()
        return
      }
      splashFx(layer, ex, ey, it)
      if (card) {
        card.classList.add('fx-hit')
        setTimeout(() => card.classList.remove('fx-hit'), 430)
      }
      resolve()
    }
  })
}

/** 送花：金色光环扩散 + 花瓣与爱心缓缓上飘 */
function blessFx(layer, x, y) {
  const ring = document.createElement('div')
  ring.className = 'fx-bless-ring'
  ring.style.left = x + 'px'
  ring.style.top = y + 'px'
  layer.appendChild(ring)
  ring.animate(
    [
      { transform: 'translate(-50%,-50%) scale(0.35)', opacity: 0.95 },
      { transform: 'translate(-50%,-50%) scale(1.6)', opacity: 0.75 },
      { transform: 'translate(-50%,-50%) scale(2.2)', opacity: 0 }
    ],
    { duration: 900, easing: 'ease-out' }
  ).onfinish = () => ring.remove()

  const marks = ['💗', '🌷', '✨', '💮', '✨', '💗', '🌸', '✨']
  for (let i = 0; i < marks.length; i++) {
    const p = document.createElement('i')
    p.className = 'fx-petal'
    p.textContent = marks[i]
    p.style.left = x + (i - marks.length / 2) * 11 + 'px'
    p.style.top = y + 'px'
    layer.appendChild(p)
    const drift = (i - marks.length / 2) * 6 + (Math.random() * 12 - 6)
    p.animate(
      [
        { transform: 'translate(-50%,-50%) scale(0.5)', opacity: 0 },
        { transform: 'translate(-50%,-90%) scale(1)', opacity: 1, offset: 0.35 },
        { transform: `translate(calc(-50% + ${drift}px), -220%) scale(0.85)`, opacity: 0 }
      ],
      { duration: 1000 + Math.random() * 280, delay: i * 40, easing: 'ease-out' }
    ).onfinish = () => p.remove()
  }
}

function splashFx(layer, x, y, it) {
  const tomato = it.item === 'TOMATO'
  const core = document.createElement('div')
  core.className = 'fx-splash'
  core.textContent = tomato ? '💥' : '💥'
  core.style.left = x + 'px'
  core.style.top = y + 'px'
  layer.appendChild(core)
  core.animate(
    [
      { transform: 'translate(-50%,-50%) scale(0.5)', opacity: 1, offset: 0 },
      { transform: 'translate(-50%,-50%) scale(1.7)', opacity: 0.9, offset: 0.45 },
      { transform: 'translate(-50%,-58%) scale(2.3)', opacity: 0, offset: 1 }
    ],
    { duration: 600, easing: 'ease-out' }
  ).onfinish = () => core.remove()

  const colors = tomato ? ['#e53935', '#ff7043', '#ffd54f'] : ['#fff59d', '#ffe082', '#ffcc80']
  for (let i = 0; i < 10; i++) {
    const dot = document.createElement('i')
    dot.className = 'fx-dot'
    dot.style.left = x + 'px'
    dot.style.top = y + 'px'
    dot.style.background = colors[i % colors.length]
    layer.appendChild(dot)
    const ang = (Math.PI * 2 * i) / 10 + Math.random() * 0.45
    const dist = 34 + Math.random() * 46
    dot.animate(
      [
        { transform: 'translate(-50%,-50%) scale(1)', opacity: 1 },
        {
          transform: 'translate(' + Math.cos(ang) * dist + 'px,' + (Math.sin(ang) * dist + 18) + 'px) translate(-50%,-50%) scale(0.3)',
          opacity: 0
        }
      ],
      { duration: 520 + Math.random() * 200, easing: 'cubic-bezier(.2,.7,.4,1)' }
    ).onfinish = () => dot.remove()
  }
}

/** 玩家在卡片上选了道具 */
async function onGift({ seat, item }) {
  await guard(() => interact(roomId, { playerId, targetSeat: seat, item }))
}

// ---------------- 生命周期 ----------------

/* ---------- 视口自适应 ---------- */
const NARROW_W = 960
const isNarrow = ref(false)
const drawer = ref('')

function syncViewport() {
  const narrow = window.innerWidth < NARROW_W
  if (narrow !== isNarrow.value) {
    isNarrow.value = narrow
    drawer.value = ''
  }
  measureBar()
}

function toggleDrawer(which) {
  drawer.value = drawer.value === which ? '' : which
}

/* ---------- 触屏查看详情（技能 / 卡牌 / 装备 / 武将）----------
   桌面端这些说明靠悬停 title / tooltip 展示，触屏没有悬停，改为点按弹出。 */
const detailPopup = ref(null)
function showDetail(title, text) {
  detailPopup.value = text ? { title, text: String(text) } : null
}
function showCardDetail(c) {
  if (!c) return
  showDetail(`${c.suitCn || ''}${c.point ?? ''}【${c.typeCn || ''}】`, c.desc)
}

onMounted(() => {
  loop()
  syncViewport()
  window.addEventListener('resize', syncViewport)
})

onUnmounted(() => {
  running = false
  if (timer) clearTimeout(timer)
  window.removeEventListener('resize', syncViewport)
  arrowTimers.forEach((t) => clearTimeout(t))
})

watch(
  () => state.value?.chat?.length,
  () => {
    nextTick(() => {
      if (chatBox.value) chatBox.value.scrollTop = chatBox.value.scrollHeight
    })
  }
)

watch(
  () => currentLines.value.length,
  () => {
    nextTick(() => {
      if (actionBox.value) actionBox.value.scrollTop = actionBox.value.scrollHeight
    })
  }
)

const beansAfter = ref(null)

watch(
  () => state.value?.status,
  async (s) => {
    if (s === 'FINISHED') {
      overVisible.value = true
      // 斗地主：刷新欢乐豆余额，结算结果已写在对局日志里
      if (state.value?.douDizhu && getToken()) {
        try {
          const res = await fetchMe()
          beansAfter.value = res.data.data?.beans ?? null
          saveUser(res.data.data)
        } catch (e) {
          /* 静默：未登录或令牌失效时不影响结算展示 */
        }
      }
    }
  }
)

// 轮到自己响应：弹一次提示框，点「知道了」后本次询问不再弹
const pendAck = ref('')
const pendKey = computed(() => {
  const p = pending.value
  if (!p) return ''
  // uid：同一个人被连续问两次（放弃后别人顶了无懈）也能重新弹提示
  return `${p.type}#${p.seat}#${p.need}#${state.value?.round ?? 0}#${p.uid ?? 0}`
})
// 选牌有自己的面板，不再叠一层提示框
// 只在「通用响应通道」和「弃牌」这两种情况下弹提示框；技能面板自己会呈现，不再叠一层
const showPendDialog = computed(
  () => pendingYours.value
    && (isRespondMode.value || isDiscardMode.value)
    && pendAck.value !== pendKey.value
)

function ackPend() {
  pendAck.value = pendKey.value
}

// 提示框 2.5s 后自动收起：保证「知道了」没点也能直接出手牌，不会被遮罩挡住
let pendAutoTimer = null
watch(
  pendKey,
  (v) => {
    if (pendAutoTimer) clearTimeout(pendAutoTimer)
    pendAutoTimer = null
    if (!v) return
    pendAutoTimer = setTimeout(() => {
      if (pendKey.value === v) pendAck.value = v
      pendAutoTimer = null
    }, 2500)
  },
  { immediate: true }
)
onUnmounted(() => {
  if (pendAutoTimer) clearTimeout(pendAutoTimer)
})

// ---------------- 待处理提醒：Windows 任务栏闪烁 / 系统通知 ----------------
// 浏览器没有 Win32 的 FlashWindowEx，网页无法直接让任务栏按钮闪烁；
// 这里用浏览器允许的两条最接近的通道：
//   ① 系统通知：Windows 会弹出原生 toast，任务栏按钮同时高亮/闪烁（需用户点一次「桌面提醒」授权）
//   ② 后台时交替改 document.title：标签页与任务栏窗口预览会跟着闪，作为无授权时的兜底
const BASE_TITLE = '三国杀'
const NOTIFY_PREF = 'sgs_desktop_notify'
const notifySupported = typeof window !== 'undefined' && 'Notification' in window
const desktopNotifyOn = ref(notifySupported && localStorage.getItem(NOTIFY_PREF) === '1')

const attentionKind = computed(() => {
  if (pendingYours.value) return 'RESPOND'
  if (myTurn.value) return 'TURN'
  return ''
})
const attentionTitle = computed(() =>
  attentionKind.value === 'RESPOND'
    ? '⚡ 轮到你响应！'
    : attentionKind.value === 'TURN'
      ? '🎮 轮到你的回合！'
      : BASE_TITLE
)
/** 同一个待处理事件只提醒一次：pending.uid 区分连续询问，回合用「轮次+座位」区分 */
const attentionKey = computed(() => {
  if (!attentionKind.value) return ''
  if (attentionKind.value === 'RESPOND') {
    return `RESPOND#${pending.value?.uid ?? ''}#${pending.value?.type ?? ''}`
  }
  return `TURN#${state.value?.round ?? 0}#${state.value?.currentSeat ?? -1}`
})

function windowIsBackground() {
  return document.hidden || !document.hasFocus()
}

// 标题交替：用户没授权系统通知时的兜底提醒
let titleTimer = null
function startTitleBlink(text) {
  if (titleTimer) return
  let on = false
  document.title = text
  titleTimer = setInterval(() => {
    on = !on
    document.title = on ? text : BASE_TITLE
  }, 700)
}
function stopTitleBlink() {
  if (titleTimer) {
    clearInterval(titleTimer)
    titleTimer = null
  }
  document.title = attentionTitle.value
}

// 系统通知：Windows 原生 toast（任务栏按钮随之高亮/闪烁），最接近 QQ 的提醒方式
let nativeNotice = null
function fireDesktopNotify(kind) {
  if (!desktopNotifyOn.value || !notifySupported || Notification.permission !== 'granted') return
  try {
    if (nativeNotice) nativeNotice.close()
    nativeNotice = new Notification(
      kind === 'RESPOND' ? '三国杀 · 轮到你响应' : '三国杀 · 轮到你的回合',
      {
        body: kind === 'RESPOND' ? '有牌局事件等你处理，点击回到牌桌' : '该你出牌了，点击回到牌桌',
        tag: 'sgs-attention',
        renotify: true
      }
    )
    nativeNotice.onclick = () => {
      window.focus()
      if (nativeNotice) nativeNotice.close()
    }
  } catch (e) {
    // 部分浏览器要求 Service Worker 才能弹通知，忽略即可，标题闪烁兜底
  }
}

// 任务栏图标角标（Chrome / Edge 支持，装成应用时最明显）
function setTaskbarBadge(on) {
  try {
    if (on) navigator.setAppBadge?.(1)
    else navigator.clearAppBadge?.()
  } catch (e) {
    /* 不支持就忽略 */
  }
}

let lastNotifiedKey = ''
function remindIfNeeded() {
  if (!attentionKind.value || !windowIsBackground()) return
  setTaskbarBadge(true)
  // 少数新版浏览器提供实验性的 requestAttention()，能直接让任务栏闪烁，有就优先用
  try {
    if (document.body && typeof document.body.requestAttention === 'function') {
      document.body.requestAttention()
    }
  } catch (e) {
    /* 不支持就忽略 */
  }
  if (attentionKey.value === lastNotifiedKey) return
  lastNotifiedKey = attentionKey.value
  fireDesktopNotify(attentionKind.value)
}

watch(
  attentionKey,
  (key) => {
    if (!key) {
      stopTitleBlink()
      setTaskbarBadge(false)
      return
    }
    if (windowIsBackground()) {
      startTitleBlink(attentionTitle.value)
      remindIfNeeded()
    } else {
      document.title = attentionTitle.value
    }
  },
  { immediate: true }
)

function onVisibilityChange() {
  if (!windowIsBackground()) {
    stopTitleBlink()
    setTaskbarBadge(false)
  } else if (attentionKind.value) {
    startTitleBlink(attentionTitle.value)
    remindIfNeeded()
  }
}
function onWindowBlur() {
  if (attentionKind.value) {
    startTitleBlink(attentionTitle.value)
    remindIfNeeded()
  }
}
function onWindowFocus() {
  stopTitleBlink()
  setTaskbarBadge(false)
}
document.addEventListener('visibilitychange', onVisibilityChange)
window.addEventListener('blur', onWindowBlur)
window.addEventListener('focus', onWindowFocus)

/** 点一次「桌面提醒」按钮，授权后由系统通知接管（浏览器要求必须用户手势才能申请） */
async function enableDesktopNotify() {
  if (!notifySupported) {
    ElMessage.warning('当前浏览器不支持桌面通知，将使用标题闪烁提醒')
    return
  }
  if (Notification.permission === 'denied') {
    ElMessage.warning('浏览器已禁用本站通知，请在地址栏左侧的站点设置里把「通知」改为允许')
    return
  }
  const perm = await Notification.requestPermission()
  if (perm === 'granted') {
    desktopNotifyOn.value = true
    localStorage.setItem(NOTIFY_PREF, '1')
    ElMessage.success('已开启桌面提醒：轮到你时 Windows 任务栏会闪烁')
  } else {
    ElMessage.warning('未开启桌面提醒，仍会在后台用标题闪烁提示')
  }
}

// ---------------- 开局时在浏览器控制台打印每位玩家的身份 ----------------
let rolePrintedRoom = ''
watch(
  () => `${state.value?.roomId || ''}#${state.value?.status || ''}`,
  () => {
    const s = state.value
    if (!s || s.status !== 'PLAYING' || rolePrintedRoom === s.roomId) return
    rolePrintedRoom = s.roomId
    const rows = s.roleList || []
    if (!rows.length) return
    console.log('%c【身份】本局全部玩家身份（仅供调试，界面不展示）', 'color:#e67e22;font-weight:bold')
    rows.forEach((t) => console.log('  ' + t))
  },
  { immediate: true }
)

onUnmounted(() => {
  stopTitleBlink()
  setTaskbarBadge(false)
  document.removeEventListener('visibilitychange', onVisibilityChange)
  window.removeEventListener('blur', onWindowBlur)
  window.removeEventListener('focus', onWindowFocus)
  if (nativeNotice) nativeNotice.close()
})

// 待响应目标变化时，清空临时选择，避免把上一轮的牌带进来
watch(
  () => `${state.value?.pending?.type || ''}#${state.value?.pending?.seat ?? -1}`,
  () => {
    selectedDiscards.value = []
    feiyangJudge.value = null
    haoshiGiveIds.value = []
    haoshiGiveTarget.value = null
    dimengIds.value = []
    qiaobianCardId.value = null
    qiaobianTakeSeats.value = []
    qiaobianMoveCardId.value = null
    qiaobianMoveTarget.value = null
    selectedCard.value = null
    selectedTargets.value = []
    pairCards.value = []
    skillMode.value = false
    skillCards.value = []
    skillTargets.value = []
    cancelLiang()
  }
)
// 换手/阶段变化时退出技能、补粮选择，避免拿着过期的选择去发动
watch(
  () => `${state.value?.currentSeat}#${state.value?.phase}`,
  () => {
    if (!canPlayNow.value) cancelSkill()
    if (!canLiang.value) cancelLiang()
  }
)

watch(
  () => state.value?.pending?.type,
  () => {
    selectedDiscards.value = []
    feiyangJudge.value = null
    selectedCard.value = null
    selectedTargets.value = []
  }
)

async function quit() {
  try {
    await ElMessageBox.confirm('确定要离开房间吗？', '提示', { type: 'warning' })
  } catch {
    return
  }
  try {
    await leaveRoom(roomId, playerId)
  } catch (e) {
    ElMessage.error(e.message || '离开失败')
    return
  }
  backToLobby()
}

/** 投降：投票条里的座位列表文案 */
function seatListText(seats) {
  if (!seats || !seats.length) return '—'
  return seats.map((x) => `${x + 1}号位 ${seatName(x)}`).join('、')
}

const surrender = computed(() => state.value?.surrender || null)
const isSurrenderProposer = computed(() =>
  !!surrender.value && surrender.value.proposerSeat === state.value?.mySeat)

/** 发起投降：需要同阵营队友全部同意 */
async function doSurrender() {
  const side = surrender.value?.factionCn || '本方'
  try {
    await ElMessageBox.confirm(
      `投降需要${side}全部存活队友同意：只要有一人反对即失败，且${side}需再等 2 轮才能重新发起。全票通过时${side}全员阵亡（不计击杀与奖惩），随后按胜负规则继续判定。确定发起吗？`,
      '发起投降',
      { type: 'warning', confirmButtonText: '发起投降', cancelButtonText: '再想想' }
    )
  } catch {
    return
  }
  await guard(() => surrenderApi(roomId, playerId))
}

async function doSurrenderVote(agree) {
  await guard(() => surrenderVoteApi(roomId, playerId, agree))
}

async function doSurrenderWithdraw() {
  await guard(() => surrenderWithdrawApi(roomId, playerId))
}

/** 新的投降投票找上门时提醒一次 */
const surrenderSeen = ref(0)
watch(
  () => state.value?.surrender?.id || 0,
  (id) => {
    if (!id || id === surrenderSeen.value) return
    surrenderSeen.value = id
    const sv = state.value?.surrender
    if (sv?.canVote) ElMessage.warning(`${sv.proposerName} 发起投降，请表决（队友全部同意才生效）`)
  }
)

/** 对局中退出：视为阵亡，本局对其他玩家继续进行 */
async function doQuit() {
  try {
    await ElMessageBox.confirm(
      '退出后你将被视为阵亡（弃置所有手牌与装备），本局对其他玩家继续进行，且本局无法再回到这张牌桌。确定退出吗？',
      '退出对局',
      { type: 'warning', confirmButtonText: '确定退出', cancelButtonText: '继续游戏' }
    )
  } catch {
    return
  }
  running = false
  if (timer) clearTimeout(timer)
  try {
    await leaveRoom(roomId, playerId)
    ElMessage.info('已退出本局，可在结算后回大厅开新桌')
  } catch (e) {
    // 房间已解散或已结束，直接回大厅
  }
  backToLobby()
}

/** 房主解散房间：等待中或对局中均可用，解散后所有玩家退回大厅 */
async function doDissolve() {
  try {
    await ElMessageBox.confirm(
      '解散后房间立即删除，房间内所有玩家都会退回大厅，且无法恢复。确定解散吗？',
      '解散房间',
      { type: 'warning', confirmButtonText: '确定解散', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await dissolveRoom(roomId, playerId)
    ElMessage.success('房间已解散')
  } catch (e) {
    ElMessage.error(e.message || '解散失败')
  }
  backToLobby()
}

function backToLobby() {
  router.replace('/')
}
</script>

<style scoped>
.game {
  height: 100vh;
  display: flex;
  flex-direction: column;
  background: #ffffff;
  overflow: hidden;
}

/* 顶栏 */
.topbar {
  flex: 0 0 46px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px;
  background: #ffffff;
  border-bottom: 1px solid #e0e0e0;
}

.tb-left, .tb-center, .tb-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.room-id {
  font-weight: 700;
  color: #b71c1c;
  letter-spacing: 1px;
}

.chip {
  font-size: 12px;
  padding: 2px 9px;
  border-radius: 10px;
  background: #f5f5f5;
  border: 1px solid #cccccc;
  color: #444;
}

.chip.phase {
  color: #2e7d32;
  border-color: #c8e6c9;
  background: #e8f5e9;
}

.chip.watch-chip {
  color: #2c4a73;
  border-color: #c3d4ea;
  background: #e8eef7;
}

.my-role {
  font-size: 12px;
  padding: 2px 10px;
  border-radius: 10px;
  font-weight: 700;
}

.r-LORD { background: #b71c1c; color: #fff; }
.r-LOYAL { background: #e65100; color: #fff; }
.r-REBEL { background: #1b5e20; color: #fff; }
.r-SPY { background: #4a148c; color: #fff; }
.r-DRAGON { background: #0d47a1; color: #fff; }
.r-TIGER { background: #bf360c; color: #fff; }

.mode-chip {
  background: #fff3e0;
  border: 1px solid #efb26b;
  color: #b35c00;
  font-weight: 700;
}

/* ① 顶部玩家信息条 */
.players-bar {
  position: relative;
  flex: 0 0 auto;
  display: flex;
  align-items: stretch;
  gap: 8px;
  /* 顶部留白给攻击箭头 */
  padding: 42px 14px 8px;
  background: #fbfbfb;
  border-bottom: 1px solid #e0e0e0;
}

/* 攻击指向箭头层：白底黑细边，不拦点击 */
.arrow-layer {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  overflow: visible;
  pointer-events: none;
  z-index: 8;
}

.arrow-g {
  animation: arrow-in 0.16s ease, arrow-out 0.45s ease 2.5s forwards;
}

/* 杆：白色粗线打底 + 黑色细线压在上面，得到白底黑边的细杆 */
.arrow-line-bg {
  fill: none;
  stroke: #fff;
  stroke-width: 5;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.arrow-line {
  fill: none;
  stroke: #222;
  stroke-width: 1.1;
  stroke-linecap: round;
  stroke-linejoin: round;
}

/* 头：白填充黑描边的实心三角 */
.arrow-head {
  fill: #fff;
  stroke: #222;
  stroke-width: 1.1;
  stroke-linejoin: round;
}

.arrow-label {
  font-size: 10px;
  fill: #333;
  text-anchor: middle;
  paint-order: stroke;
  stroke: #fff;
  stroke-width: 3px;
  stroke-linejoin: round;
}

@keyframes arrow-in {
  from { opacity: 0; }
  to { opacity: 1; }
}

@keyframes arrow-out {
  to { opacity: 0; }
}

/* 主体三栏 */
.body {
  flex: 1;
  display: flex;
  min-height: 0;
}

/* ② 历史轮 */
.history {
  flex: 0 0 232px;
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: #fafafa;
  border-right: 1px solid #e0e0e0;
}

.pane-head {
  flex: 0 0 34px;
  display: flex;
  align-items: center;
  padding: 0 12px;
  font-size: 12px;
  letter-spacing: 4px;
  color: #444;
  border-bottom: 1px solid #e8e8e8;
  background: #f5f5f5;
}

.hist-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}

.hist-item {
  border: 1px solid #e4e4e4;
  border-radius: 8px;
  background: #ffffff;
  margin-bottom: 6px;
  overflow: hidden;
}

.hist-item.open { border-color: #d9c9a3; }

.hist-title {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 7px 9px;
  border: 0;
  background: transparent;
  font-family: inherit;
  font-size: 12px;
  color: #333;
  cursor: pointer;
  text-align: left;
}

.hist-title:hover { background: #f7f7f7; }

.hist-arrow { flex: 0 0 10px; color: #999; font-size: 11px; }
.hist-name { flex: 1; font-weight: 600; color: #1a1a1a; }
.hist-count { flex: 0 0 auto; font-size: 10px; color: #999; }

.hist-body {
  padding: 2px 10px 8px 12px;
  border-top: 1px dashed #ececec;
  max-height: 260px;
  overflow-y: auto;
}

.hist-line {
  margin: 3px 0;
  font-size: 12px;
  line-height: 1.65;
  color: #555;
  word-break: break-all;
}

.hist-time {
  margin-right: 5px;
  color: #a8b0b6;
  font-variant-numeric: tabular-nums;
}

.hist-empty {
  padding: 14px 10px;
  font-size: 12px;
  color: #b0b0b0;
  text-align: center;
}

/* ③ 中间：本轮行动区 */
.stage {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 10px 14px 12px;
}

.stage-head {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  padding: 6px 12px;
  border-radius: 8px;
  background: #fffdf5;
  border: 1px solid #e8dcb5;
  border-left: 4px solid #c9a227;
}

.sh-left, .sh-right { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.sh-right { gap: 5px; }

.sh-round {
  font-size: 19px;
  font-weight: 700;
  letter-spacing: 2px;
  color: #8a6d1f;
}

.sh-phase {
  font-size: 11px;
  padding: 1px 8px;
  border-radius: 9px;
  border: 1px solid #c8e6c9;
  background: #e8f5e9;
  color: #2e7d32;
}

.sh-phase.ph-DISCARD { color: #8a6d1f; border-color: #f0c36d; background: #fff7e6; }
.sh-phase.ph-JUDGE, .sh-phase.ph-DRAW { color: #2c4a73; border-color: #c3d4ea; background: #e8eef7; }

.sh-turn { font-size: 13px; color: #333; }

.sh-general {
  font-style: normal;
  margin-left: 5px;
  font-size: 11px;
  padding: 0 5px;
  border-radius: 7px;
  background: #f2f2f2;
  color: #555;
}

.stat-chip {
  font-size: 11px;
  padding: 1px 7px;
  border-radius: 9px;
  background: #ffffff;
  border: 1px solid #e0e0e0;
  color: #444;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

/* 轮到我响应：安静的提示框（白底黑框）+ 灰暗遮罩，不做闪烁动画 */
.surrender-bar {
  position: fixed;
  top: 54px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 2000;
  width: min(560px, 92vw);
  padding: 12px 14px;
  background: #fffdf5;
  border: 1.5px solid #c0392b;
  border-radius: 12px;
  box-shadow: 0 12px 34px rgba(0, 0, 0, 0.28);
}
.surrender-bar.mine { border-color: #c0392b; background: #fff6f2; }
.sb-title { font-size: 14px; font-weight: 700; color: #c0392b; }
.sb-progress { margin-left: 6px; font-size: 12px; color: #7a5220; }
.sb-seats { margin-top: 7px; display: flex; flex-wrap: wrap; gap: 6px; font-size: 12px; }
.sb-tag { padding: 2px 7px; border-radius: 10px; background: #f2f2f2; color: #606266; }
.sb-tag.ok { background: #e8f6ec; color: #2f7d43; }
.sb-tag.no { background: #fdecea; color: #b03a2e; }
.sb-tag.wait { background: #fff5e0; color: #8a6d1f; }
.sb-actions { margin-top: 9px; display: flex; gap: 8px; justify-content: flex-end; }
.sb-note { margin-top: 7px; font-size: 12px; color: #8a7654; }

.pend-mask {
  position: fixed;
  inset: 0;
  z-index: 86;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  background: rgba(0, 0, 0, 0.42);
}

.pend-dialog {
  position: relative;
  width: min(420px, 92vw);
  padding: 18px 20px 14px;
  background: #fff;
  border: 1.5px solid #1a1a1a;
  border-radius: 10px;
  box-shadow: 0 18px 48px rgba(0, 0, 0, 0.28);
}

.pd-title {
  padding-right: 92px;
  font-size: 16px;
  font-weight: 700;
  letter-spacing: 1px;
  color: #1a1a1a;
  margin-bottom: 8px;
}

.pd-body {
  font-size: 14px;
  line-height: 1.65;
  color: #333;
  margin-bottom: 14px;
  word-break: break-all;
}

.pd-actions {
  display: flex;
  justify-content: flex-end;
}

/* 状态提示：直接用 el-alert，只调整内部排版 */
.hint-bar {
  flex: 0 0 auto;
  border-radius: 8px;
  padding: 6px 12px;
}

.hint-bar :deep(.el-alert__content) {
  width: 100%;
}

.hint-bar :deep(.el-alert__icon) {
  align-self: center;
}

.hint-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.tip { font-size: 14px; letter-spacing: 1px; }

.pp-actions { display: flex; align-items: center; gap: 6px; margin-left: auto; }
.pp-actions .el-button { margin: 0; }
.pp-text { font-size: 12px; }

/* 本轮记录：字号大于历史轮，突出当前战况 */
.action-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 10px 14px;
  border-radius: 10px;
  background: #ffffff;
  border: 1px solid #e4e4e4;
}

.action-line {
  display: flex;
  align-items: baseline;
  padding: 4px 0;
  font-size: 15px;
  line-height: 1.65;
  color: #1f1f1f;
  border-bottom: 1px dashed #f0f0f0;
  word-break: break-all;
}

.action-line:last-child { border-bottom: 0; }

.al-time {
  flex: 0 0 auto;
  margin-right: 8px;
  font-size: 12px;
  color: #a8b0b6;
  font-variant-numeric: tabular-nums;
}

.al-text { flex: 1; min-width: 0; word-break: break-all; }

.action-empty {
  padding: 22px 0;
  text-align: center;
  font-size: 13px;
  color: #b0b0b0;
}

/* 等待区 */
.waiting {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
}

.waiting h2 {
  margin: 0;
  font-size: 34px;
  letter-spacing: 6px;
  color: #1a1a1a;
}

.wait-sub { margin: 0; color: #666; font-size: 13px; }

.wait-actions { display: flex; align-items: center; gap: 12px; }

.wait-players { display: flex; flex-direction: column; gap: 6px; margin: 6px 0 4px; }

.wait-player {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 240px;
  padding: 8px 14px;
  border-radius: 8px;
  background: #fafafa;
  border: 1px solid #e0e0e0;
}

.num {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: #eeeeee;
  color: #333;
  font-size: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.wname { flex: 1; font-size: 14px; }

.host-tag {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 3px;
  background: #b71c1c;
  color: #fff;
}

.bot-tag {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 3px;
  background: #455a64;
  color: #fff;
}

.hint { font-size: 12px; color: #555; margin: 0; }

/* 选将 */
.choosing {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-start;
  gap: 12px;
  padding: 12px 16px 16px;
  overflow: hidden;
}

/* 候选列表单独滚动，确认按钮和“其他人选择状态”始终留在视口内 */
.cand-scroll {
  flex: 1;
  min-height: 0;
  width: 100%;
  overflow-y: auto;
  padding: 4px 6px 10px;
}

.choosing h2 {
  margin: 0;
  font-size: 28px;
  letter-spacing: 4px;
  color: #1a1a1a;
}

/* 主公先选：公开后的武将横幅 */
.lord-pick-banner {
  width: min(760px, 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  flex-wrap: wrap;
  padding: 9px 16px;
  border-radius: 10px;
  border: 1px dashed #c9a24a;
  background: #fffaf0;
  color: #6b4d12;
  font-size: 14px;
}
.lord-pick-banner.revealed {
  border-style: solid;
  background: #fff4d6;
  box-shadow: 0 2px 10px rgba(190, 145, 40, 0.18);
}
.lord-pick-tag {
  padding: 1px 8px;
  border-radius: 999px;
  background: #b8860b;
  color: #fff;
  font-size: 12px;
  letter-spacing: 1px;
}
.lord-pick-banner b { color: #8a4b00; font-size: 16px; }
.lord-pick-skills { color: #8a6d3b; font-size: 12px; }

.cand-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  gap: 16px;
  width: 100%;
  max-width: 860px;
  margin: 0 auto;
}

.cand-group {
  margin: 16px auto 8px;
  max-width: 860px;
  font-size: 13px;
  color: #8a6d1f;
  display: flex;
  align-items: center;
  gap: 10px;
}

.cand-group::after { content: ''; flex: 1; height: 1px; background: #eee4d2; }

.cand-list.old .cand { background: #fbf9f4; border-color: #e5ddcc; }
/* 上一批候选被点选时，必须和当前批一样明显（否则会被上面的灰底规则覆盖） */
.cand-list.old .cand.active {
  border-color: #b71c1c;
  background: #fffafa;
  box-shadow: 0 0 0 3px rgba(183, 28, 28, 0.16), 0 6px 18px rgba(183, 28, 28, 0.18);
}

.cand {
  width: auto;
  padding: 16px;
  border: 2px solid #dcdcdc;
  border-radius: 12px;
  background: #ffffff;
  cursor: pointer;
  transition: border-color 0.15s ease, transform 0.15s ease, box-shadow 0.15s ease;
}

.cand:hover { border-color: #b71c1c; transform: translateY(-3px); }

.cand.active {
  border-color: #b71c1c;
  background: #fffafa;
  box-shadow: 0 0 0 3px rgba(183, 28, 28, 0.16), 0 6px 18px rgba(183, 28, 28, 0.18);
}

.cand.active .cand-name { color: #b71c1c; }

.cand.locked { cursor: default; opacity: 0.78; }
.cand.locked:hover { transform: none; }

.cand-head { display: flex; align-items: baseline; gap: 8px; }
.cand-name { font-size: 24px; font-weight: 700; color: #1a1a1a; }
.cand-gender { font-size: 12px; color: #777; }
.cand-hp { font-size: 11px; font-weight: 700; color: #c0392b; background: #fdecea; border: 1px solid #f5b7b1; border-radius: 8px; padding: 0 6px; }
.cand-skills { margin-top: 10px; display: flex; flex-direction: column; gap: 8px; }
.cand-skill-line { display: flex; align-items: baseline; gap: 6px; }
.cand-skill { font-size: 14px; font-weight: 600; color: #b71c1c; }
.cand-kind { font-size: 10px; color: #8a6d1f; background: #fff7e6; border: 1px solid #f0c36d; border-radius: 8px; padding: 0 5px; }
.cand-desc { margin-top: 3px; font-size: 12px; color: #555; line-height: 1.55; }
.cand-foot { margin-top: 10px; padding-top: 8px; border-top: 1px dashed #e2c9c9; }

.cand-actions {
  min-height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
  gap: 10px;
  flex: 0 0 auto;
}

.cand-actions .hint {
  flex: 1 0 100%;
  text-align: center;
}

.choosing-others { display: flex; gap: 10px; flex-wrap: wrap; justify-content: center; }

.other-chip {
  font-size: 12px;
  padding: 4px 12px;
  border-radius: 12px;
  background: #f5f5f5;
  color: #666;
  border: 1px solid #e0e0e0;
}

.other-chip.done { background: #ffffff; color: #1a1a1a; border-color: #b71c1c; }

/* ④ 右侧聊天 */
.chat {
  flex: 0 0 288px;
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: #fafafa;
  border-left: 1px solid #e0e0e0;
}

.chat-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 8px 12px;
  font-size: 12px;
  line-height: 1.65;
  color: #333;
  background: #ffffff;
}

.chat-line { margin-bottom: 5px; word-break: break-all; }
.chat-name { color: #b71c1c; font-weight: 600; margin-right: 5px; }
.chat-line.watcher .chat-name { color: #2c4a73; }
.chat-line.mine .chat-text { color: #1a1a1a; }

/* 道具互动的系统记录：居中浅色，不占发言人的名字位 */
.chat-line.system {
  text-align: center;
  margin: 7px 0;
}

.chat-line.system .chat-text {
  font-size: 11px;
  color: #9e9e9e;
  background: #f5f5f5;
  border-radius: 9px;
  padding: 2px 8px;
  display: inline-block;
}
.chat-empty { color: #999; }

.chat-presets {
  flex: 0 0 auto;
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  padding: 7px 10px 0;
  background: #fafafa;
}
.chat-presets.collapsed {
  padding-bottom: 7px;
}
.chat-presets-head {
  flex: 0 0 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.chat-presets-label {
  font-size: 11px;
  color: #999;
  line-height: 20px;
  margin-right: 1px;
}
.chat-presets-toggle {
  border: none;
  background: transparent;
  color: #999;
  font-size: 11px;
  line-height: 20px;
  padding: 0 2px;
  cursor: pointer;
}
.chat-presets-toggle:hover {
  color: #7a4b12;
}
.chat-preset {
  max-width: 100%;
  padding: 2px 8px;
  border-radius: 10px;
  border: 1px solid #e0c9a6;
  background: #fff8ec;
  color: #7a4b12;
  font-size: 11px;
  line-height: 16px;
  cursor: pointer;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.chat-preset:hover { background: #ffefd0; border-color: #c9a24a; }

.chat-input {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  border-top: 1px solid #e0e0e0;
  background: #fafafa;
}

.chat-input .el-input { flex: 1; }
.chat-input .el-button { margin: 0; }

/* ⑤ 我的状态与装备区 */
.self-bar {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 6px 14px;
  background: #fbfbfb;
  border-top: 1px solid #e0e0e0;
}

.self-info { display: flex; align-items: center; gap: 10px; }
.self-name { font-size: 14px; font-weight: 700; }
.self-general { font-size: 12px; color: #444; }
.self-kingdom,
.cand-kingdom {
  font-size: 10px;
  line-height: 15px;
  padding: 0 5px;
  border-radius: 8px;
  color: #fff;
  font-weight: 700;
}
.k-wei { background: #3b6fd4; }
.k-shu { background: #c0392b; }
.k-wu { background: #2fa15a; }
.k-qun { background: #7a6a55; }
.k-shen { background: #b8860b; }
.k-yao { background: #8e44ad; }
.self-skill {
  font-size: 10px;
  padding: 0 6px;
  border-radius: 8px;
  background: #fff7e6;
  border: 1px solid #f0c36d;
  color: #8a6d1f;
  cursor: help;
}
.self-skill.skill-used { opacity: 0.5; text-decoration: line-through; }
.self-mark {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 9px;
  background: #2f2a1e;
  color: #f4d58d;
  border: 1px solid #6b5a2e;
  white-space: nowrap;
}
.self-mark.xingtu-mark {
  background: #f3f0ff;
  color: #4b2f9e;
  border-color: #a99ae0;
  font-weight: 700;
}
.self-mark.pojun-mark {
  background: #fff4e5;
  color: #8a4b00;
  border-color: #d9a55b;
  font-weight: 700;
}
.self-mark.chuang-mark {
  background: #f7f2e8;
  color: #6b4d12;
  border-color: #b9a06a;
  font-weight: 700;
}
.self-mark.duanmai-mark {
  background: #f5ebfa;
  color: #5d2b7a;
  border-color: #b48ecb;
  font-weight: 700;
}
.self-mark.flip-mark {
  background: #ede7f6;
  color: #4527a0;
  border-color: #b39ddb;
  font-weight: 700;
}
.self-hp .hp-compact {
  font-size: 14px;
  color: #c0392b;
  font-weight: 700;
  letter-spacing: 0.5px;
  white-space: nowrap;
}
.self-hp { font-size: 14px; color: #e53935; letter-spacing: 1px; }
.heart.empty { color: #cccccc; }

.self-equips { display: flex; align-items: center; gap: 6px; }

.eq-label { font-size: 11px; color: #888; letter-spacing: 1px; }
.eq-slot {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 4px;
  background: #ffffff;
  border: 1px dashed #a8a8a8;
  color: #999;
}

.eq-slot.filled {
  border-style: solid;
  border-color: #b71c1c;
  color: #b71c1c;
  background: #fffafa;
  cursor: help;
}

/* 制衡时可以把装备一起弃掉 */
.eq-slot.pickable {
  cursor: pointer;
  border-color: #e6a23c;
  animation: eq-pulse 1.4s ease-in-out infinite;
}

.eq-slot.picked {
  background: #e6a23c;
  border-color: #b9791c;
  color: #fff;
  animation: none;
  box-shadow: 0 0 0 2px rgba(230, 162, 60, 0.35);
}

@keyframes eq-pulse {
  0%, 100% { box-shadow: 0 0 0 0 rgba(230, 162, 60, 0.5); }
  50% { box-shadow: 0 0 0 3px rgba(230, 162, 60, 0.18); }
}

.self-judges { display: flex; align-items: center; gap: 4px; }

.judge {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 3px;
  background: #f3eafd;
  border: 1px solid #c9b3e8;
  color: #4a148c;
}

/* ⑤ 手牌区 */
.hand-bar {
  flex: 0 0 152px;
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 8px 18px;
  background: #ffffff;
  border-top: 1px solid #e0e0e0;
}

.hand {
  flex: 1;
  display: flex;
  gap: 11px;
  overflow-x: auto;
  overflow-y: hidden;
  padding: 18px 4px 4px;
  align-items: flex-end;
}

.no-hand { color: #555; font-size: 13px; }

/* 木牛流马下的粮：紧挨手牌，但一眼能看出不是手牌 */
.liang-shelf {
  display: flex;
  align-items: flex-end;
  gap: 11px;
  padding: 4px 10px;
  margin-left: 8px;
  border-left: 2px dashed #b08948;
  background: linear-gradient(180deg, #fff9e6, #fbeeda);
  border-radius: 10px;
}

.liang-tag {
  font-size: 12px;
  font-weight: 700;
  color: #8d6e1f;
  white-space: nowrap;
}

/* 补粮时目标按钮多，横向展开 */
.ops.liang-ops {
  width: auto;
  max-width: 48vw;
  flex-direction: row;
  flex-wrap: wrap;
  align-items: center;
}

.ops {
  flex: 0 0 auto;
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 168px;
}

.ops .el-button { margin: 0; width: 100%; }

/* 白底上让禁用态也看得清 */
.ops :deep(.el-button:not(.el-button--danger):not(.el-button--warning)) {
  border-color: #c8c8c8;
}

.ops :deep(.el-button.is-disabled) {
  opacity: 1;
  background: #f5f5f5;
  border-color: #cccccc;
  color: #444;
}

/* 弹窗 */
.over { text-align: center; padding: 10px 0; }
.winner { font-size: 26px; font-weight: 700; color: #b71c1c; letter-spacing: 3px; }
.my-role-final { margin-top: 10px; font-size: 13px; color: #444; }

/* 加载 */
.loading-screen {
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
}

.loading-text { color: #666; letter-spacing: 3px; font-size: 14px; }

/* ---------------- 互动道具动画 ---------------- */

/* 收起后显示的「展开弹窗」浮动按钮：浅蓝色，与弹窗右上角的收起按钮保持一致 */
.overlay-toggle {
  position: fixed;
  right: 18px;
  bottom: 18px;
  z-index: 200;
  padding: 8px 16px;
  border: 1px solid #8ec9e8;
  border-radius: 20px;
  background: linear-gradient(180deg, #eaf7ff 0%, #cbe8fa 100%);
  color: #145a86;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 4px 14px rgba(53, 132, 182, 0.24);
}
.overlay-toggle:hover {
  background: linear-gradient(180deg, #d9f0ff 0%, #b8dcf5 100%);
  box-shadow: 0 6px 16px rgba(53, 132, 182, 0.3);
}
/* 收起时隐藏所有操作遮罩，但不影响顶栏、手牌与牌桌 */
.game.overlay-collapsed .pick-mask,
.game.overlay-collapsed .star-mask,
.game.overlay-collapsed .pend-mask {
  display: none !important;
}

.pick-mask {
  position: fixed;
  inset: 0;
  z-index: 95;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(20, 20, 20, 0.55);
}

.pick-panel {
  position: relative;
  width: min(430px, 90vw);
  max-height: 78vh;
  overflow: auto;
  padding: 18px 18px 14px;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 20px 52px rgba(0, 0, 0, 0.38);
  animation: pick-in 0.18s ease;
}

@keyframes pick-in {
  from { opacity: 0; transform: translateY(10px) scale(0.98); }
  to { opacity: 1; transform: none; }
}

.pick-title {
  padding-right: 92px;
  font-size: 16px;
  font-weight: 700;
  color: #b71c1c;
  margin-bottom: 4px;
}

.pick-sub { font-size: 12px; color: #8a8a8a; margin-bottom: 12px; }

/* 自由模式 */
.free-mode-bar { font-size: 12px; color: #2e7d32; margin: 4px 0 8px; }
.free-badge {
  display: inline-block;
  margin-right: 6px;
  padding: 1px 8px;
  border-radius: 9px;
  background: #e8f5e9;
  border: 1px solid #9ccc9f;
  color: #2e7d32;
  font-weight: 700;
}
.free-switch { margin: 14px 0 6px; display: flex; flex-direction: column; gap: 4px; align-items: center; }

.pool-switch .pool-label { font-size: 13px; color: #666; }

.pool-switch .pool-select { width: 260px; }
.free-switch-tip { font-size: 12px; color: #8a8a8a; }
.cand-search { max-width: 360px; margin: 0 auto 12px; }
.cand-list.free {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(230px, 1fr));
  gap: 10px;
  max-height: 54vh;
  overflow-y: auto;
  padding-right: 4px;
}
.cand-list.free .cand { width: auto; }

.pick-list { display: flex; flex-direction: column; gap: 8px; }

.pick-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
  align-items: flex-start;
  padding: 10px 12px;
  border-radius: 9px;
  border: 1px solid #e2e2e2;
  background: #fafafa;
  cursor: pointer;
  text-align: left;
  transition: border-color 0.15s ease, background 0.15s ease, transform 0.15s ease, box-shadow 0.15s ease;
}

.pick-item:hover {
  border-color: #ff8f00;
  background: #fff8ef;
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(255, 143, 0, 0.18);
}

.pick-item.on { border-color: #ff8f00; background: #fff4e5; box-shadow: inset 0 0 0 1px #ffd08a; }

/* 遗计面板里的角色卡片：横排小卡 */
.star-targets {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 8px;
  max-height: 200px;
  overflow-y: auto;
}

.pick-item.hand { border-color: #c8e6c9; background: #f4fbf4; }
.pick-item.hand:hover { border-color: #66bb6a; background: #eef8ef; box-shadow: 0 4px 12px rgba(102, 187, 106, 0.2); }

.pi-name { font-size: 14px; font-weight: 700; color: #1a1a1a; }
.pi-meta { font-size: 12px; color: #7a7a7a; line-height: 1.35; }

.fx-layer {
  position: fixed;
  inset: 0;
  pointer-events: none;
  overflow: hidden;
  z-index: 3000;
}

.fx-layer :deep(.fx-fly) {
  position: absolute;
  font-size: 30px;
  line-height: 1;
  will-change: left, top, transform;
  filter: drop-shadow(0 5px 7px rgba(0, 0, 0, 0.28));
}

.fx-layer :deep(.fx-splash) {
  position: absolute;
  font-size: 34px;
  line-height: 1;
}

.fx-layer :deep(.fx-dot) {
  position: absolute;
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.fx-layer :deep(.fx-fly-gift) {
  font-size: 34px;
  filter: drop-shadow(0 6px 10px rgba(233, 30, 99, 0.35));
}

.fx-layer :deep(.fx-bless-ring) {
  position: absolute;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  border: 3px solid #ffd54f;
  box-shadow: 0 0 22px rgba(255, 213, 79, 0.95), 0 0 44px rgba(255, 193, 7, 0.5) inset;
}

.fx-layer :deep(.fx-petal) {
  position: absolute;
  font-size: 15px;
  line-height: 1;
  will-change: transform, opacity;
}

.pcard.fx-bless {
  animation: pc-bless 0.95s ease;
}

@keyframes pc-bless {
  0%, 100% { transform: none; box-shadow: none; }
  35% {
    transform: translateY(-4px) scale(1.03);
    box-shadow: 0 0 0 2px #ffd54f, 0 10px 26px rgba(255, 193, 7, 0.55);
  }
  70% {
    transform: translateY(-1px) scale(1.01);
    box-shadow: 0 0 0 2px rgba(255, 213, 79, 0.55), 0 6px 18px rgba(255, 193, 7, 0.35);
  }
}

.fx-toast {
  position: fixed;
  left: 50%;
  top: 84px;
  transform: translateX(-50%);
  padding: 7px 16px;
  border-radius: 18px;
  background: rgba(33, 33, 33, 0.86);
  color: #fff;
  font-size: 13px;
  letter-spacing: 0.5px;
  pointer-events: none;
  z-index: 3001;
}

.fx-fade-enter-active,
.fx-fade-leave-active { transition: opacity 0.2s ease, transform 0.2s ease; }

.fx-fade-enter-from,
.fx-fade-leave-to { opacity: 0; transform: translate(-50%, -6px); }

/* ================= 视口自适应 ================= */
/* 移动端地址栏伸缩时也保持满屏 */
.game { height: 100vh; height: 100dvh; }

/* 中等宽度：先收窄两侧栏，给主战区让位 */
@media (max-width: 1280px) {
  .history { flex: 0 0 188px; }
  .chat { flex: 0 0 236px; }
}

@media (max-width: 1080px) {
  .history { flex: 0 0 166px; }
  .chat { flex: 0 0 206px; }
  .stage { padding: 8px 10px 10px; }
  .hand-bar { gap: 12px; padding: 8px 12px; }
  .ops { width: 150px; }
}

/* 窄屏：两侧栏收进抽屉，主战区独占整屏 */
.drawer-btn {
  display: none;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 26px;
  padding: 0;
  font-size: 12px;
  color: #444;
  background: #fff;
  border: 1px solid #d0d0d0;
  border-radius: 6px;
  cursor: pointer;
}

.game.narrow .drawer-btn { display: inline-flex; }
.game.narrow .drawer-btn:hover { background: #f5f5f5; }

.game.narrow .topbar { padding: 0 8px; }
.game.narrow .tb-left,
.game.narrow .tb-center,
.game.narrow .tb-right { gap: 6px; }
/* 牌堆/弃牌在主战区也有，顶栏这里只留身份 */
.game.narrow .tb-center .chip { display: none; }
.game.narrow .room-id { font-size: 12px; }

.game.narrow .history:not(.open),
.game.narrow .chat:not(.open) { display: none; }

.game.narrow .history.open,
.game.narrow .chat.open {
  position: fixed;
  top: 46px;
  bottom: 0;
  z-index: 88;
  width: min(86vw, 340px);
  background: #fafafa;
  box-shadow: 0 10px 32px rgba(0, 0, 0, 0.22);
}

.game.narrow .history.open { left: 0; border-right: 1px solid #e0e0e0; }
.game.narrow .chat.open { right: 0; border-left: 1px solid #e0e0e0; }

.drawer-mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 46px;
  bottom: 0;
  z-index: 87;
  background: rgba(0, 0, 0, 0.38);
  backdrop-filter: blur(1px);
}

.pane-close {
  margin-left: auto;
  width: 22px;
  height: 22px;
  padding: 0;
  font-size: 15px;
  line-height: 1;
  color: #555;
  background: #fff;
  border: 1px solid #d0d0d0;
  border-radius: 5px;
  cursor: pointer;
}

.pane-close:hover { background: #f0f0f0; }

/* 玩家卡片：窄屏不再挤压，改为横向滚动 */
.game.narrow .players-bar {
  padding: 38px 8px 6px;
  overflow-x: auto;
  overflow-y: hidden;
}

.game.narrow .players-bar :deep(.pcard) {
  flex: 0 0 146px;
  padding: 8px 9px 7px;
}

/* 窄卡片里红心改成 4/4 数字，标题行才放得下 */
.game.narrow .players-bar :deep(.pc-hp) { display: none; }
.game.narrow .players-bar :deep(.pc-hp-num) { display: inline; }
.game.narrow .players-bar :deep(.pc-role) { font-size: 9px; padding: 1px 4px; }
.game.narrow .players-bar :deep(.pc-name) { font-size: 12px; }
.game.narrow .players-bar :deep(.pc-skill) { font-size: 8px; padding: 0 3px; }
.game.narrow .players-bar :deep(.pc-kd) { display: none; }
/* 窄卡片放不下右上角标签，挪到底部右侧 */
.game.narrow .players-bar :deep(.pc-turn) { top: auto; bottom: 5px; right: 6px; font-size: 8px; padding: 1px 4px; }
.game.narrow .players-bar :deep(.pcard.current .pc-head) { padding-right: 4px; }

/* 主战区与底部操作区 */
.game.narrow .stage { padding: 6px 8px 8px; gap: 6px; }
.game.narrow .stage-head { padding: 5px 8px; gap: 6px; }
.game.narrow .sh-turn { font-size: 12px; }
.game.narrow .sh-right .stat-chip:nth-child(n + 4) { display: none; }

.game.narrow .self-bar { flex-wrap: wrap; gap: 8px; padding: 5px 8px; }
.game.narrow .hand-bar { flex: 0 0 132px; gap: 10px; padding: 6px 8px; }
.game.narrow .hand { gap: 7px; padding: 14px 2px 2px; }
.game.narrow .hand :deep(.card) { width: 63px; height: 90px; }
.game.narrow .hand :deep(.card .name) { font-size: 14px; }
.game.narrow .ops { width: 122px; gap: 6px; }
.game.narrow .ops :deep(.el-button) { padding-left: 6px; padding-right: 6px; font-size: 12px; }

/* 低高度屏：压缩上下固定区，保证中间战场可见 */
@media (max-height: 760px) {
  .players-bar { padding-top: 34px; }
  .game.narrow .players-bar { padding-top: 30px; }
  .hand-bar { flex: 0 0 132px; }
  .self-bar { padding-top: 4px; padding-bottom: 4px; }
}

@media (max-height: 620px) {
  .topbar { flex: 0 0 40px; }
  .hand-bar { flex: 0 0 118px; }
  .game.narrow .history.open,
  .game.narrow .chat.open { top: 40px; }
  .drawer-mask { top: 40px; }
  .hand { padding-top: 10px; }
  .hand :deep(.card) { width: 60px; height: 86px; }
}

/* 手机竖屏（≤600px）：进一步压缩上下固定区，保证战场与手牌一屏完整可见 */
@media (max-width: 600px) {
  .game.narrow .topbar { flex: 0 0 42px; padding: 0 6px; }
  .game.narrow .players-bar { padding: 30px 6px 4px; }
  .game.narrow .players-bar :deep(.pcard) { flex: 0 0 126px; padding: 5px 6px 6px; }
  .game.narrow .players-bar :deep(.pc-name) { font-size: 11px; }
  .game.narrow .players-bar :deep(.pc-general) { font-size: 10px; }
  .game.narrow .players-bar :deep(.pc-skill) { font-size: 8px; padding: 0 3px; }
  .game.narrow .players-bar :deep(.pc-mark) { font-size: 8px; }
  .game.narrow .self-bar { gap: 4px 6px; padding: 4px 6px; }
  .game.narrow .self-info { gap: 5px; }
  .game.narrow .self-name { font-size: 12px; }
  .game.narrow .self-general { font-size: 10px; }
  .game.narrow .self-kingdom { font-size: 9px; }
  .game.narrow .self-skill { font-size: 9px; padding: 0 4px; }
  .game.narrow .self-mark { font-size: 9px; padding: 0 4px; }
  .game.narrow .self-hp { font-size: 12px; }
  .game.narrow .eq-label { font-size: 9px; }
  .game.narrow .eq-slot { font-size: 9px; padding: 1px 5px; }
  .game.narrow .judge { font-size: 9px; }
  .game.narrow .hand-bar { flex: 0 0 114px; gap: 6px; padding: 4px 6px; }
  .game.narrow .hand { gap: 5px; padding: 11px 2px 2px; }
  .game.narrow .hand :deep(.card) { width: 58px; height: 82px; }
  .game.narrow .hand :deep(.card .name) { font-size: 12px; }
  .game.narrow .ops { width: 98px; gap: 5px; }
  .game.narrow .ops :deep(.el-button) { padding: 4px 4px; font-size: 11px; }
}

/* 神·诸葛亮【七星】选牌面板 */
.star-mask {
  position: fixed;
  inset: 0;
  z-index: 120;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(20, 20, 30, 0.55);
  backdrop-filter: blur(2px);
}
.star-panel {
  position: relative;
  width: min(920px, 94vw);
  max-height: 88vh;
  overflow: auto;
  padding: 18px 20px;
  background: #fffdf5;
  border: 2px solid #b08a4f;
  border-radius: 12px;
  box-shadow: 0 18px 50px rgba(0, 0, 0, 0.35);
}
.star-title { padding-right: 92px; font-size: 17px; font-weight: 700; color: #7a5220; }
.star-sub { margin-top: 5px; font-size: 12px; color: #8a7654; line-height: 1.5; }
.guangu-count-label { font-size: 12px; color: #8a7654; margin-right: 6px; align-self: center; }
.star-section { margin-top: 14px; }
.star-label {
  margin-bottom: 8px;
  font-size: 12px;
  font-weight: 600;
  color: #6b5a3e;
}
.star-cards { display: flex; flex-wrap: wrap; gap: 8px; }
.guanxing-list { display: flex; flex-direction: column; gap: 6px; margin-top: 6px; }
.guanxing-row { display: flex; align-items: center; gap: 6px; }
.gx-idx { width: 18px; color: #909399; font-size: 12px; text-align: right; }
.gx-card { font-size: 13px; color: #303133; }
.gx-card.red { color: #c45656; }

.star-actions {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
  margin-top: 16px;
}
.qimou-actions { flex-wrap: wrap; justify-content: flex-start; }

/* 神速 / 据守的选项按钮 */
.opt-list { display: flex; flex-direction: column; gap: 8px; }
.opt-btn {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 12px;
  border: 1px solid #e2cda6;
  border-radius: 8px;
  background: #fffdf5;
  color: #6b5a3e;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease, box-shadow 0.15s ease;
}
.opt-btn:hover { border-color: #b08a4f; background: #fff9ec; }
.opt-btn.on {
  border-color: #b08a4f;
  background: #fbf3e3;
  box-shadow: inset 0 0 0 1px #e2cda6;
  color: #7a5220;
  font-weight: 700;
}
.opt-btn:disabled { opacity: 0.45; cursor: not-allowed; }
.opt-note { font-size: 11px; font-weight: 400; color: #a8946f; }

/* 解围：场上牌 + 持有者标签 */
.field-card-pick { display: flex; flex-direction: column; align-items: center; gap: 4px; }
.field-owner {
  max-width: 80px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 10px;
  color: #8a7654;
}

.tuxi-seats {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 6px;
}

.luoyi-panel { width: min(520px, 92vw); }

/* 破军：目标手牌的背面（不泄露牌面） */
.pojun-back {
  width: 58px;
  height: 82px;
  border-radius: 7px;
  border: 1px solid #7f8c8d;
  background: repeating-linear-gradient(45deg, #455a64, #455a64 5px, #37474f 5px, #37474f 10px);
  color: #eceff1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  font-size: 12px;
  cursor: pointer;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.18);
}
.pojun-back small { font-size: 9px; opacity: 0.75; }
.pojun-back.on {
  border-color: #ff8f00;
  box-shadow: 0 0 0 3px rgba(255, 143, 0, 0.35);
  transform: translateY(-2px);
}
.luoyi-note {
  margin-top: 12px;
  padding: 8px 10px;
  font-size: 12px;
  color: #7a5220;
  background: #fbf3e3;
  border: 1px solid #e2cda6;
  border-radius: 8px;
}

/* 触屏详情弹窗：技能 / 卡牌 / 装备 / 武将说明（桌面悬停 title 的触屏等价交互） */
.detail-mask {
  position: fixed;
  inset: 0;
  z-index: 3005;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 22px;
  background: rgba(0, 0, 0, 0.45);
}
.detail-panel {
  width: 100%;
  max-width: 340px;
  max-height: 70vh;
  overflow-y: auto;
  padding: 16px 16px 12px;
  background: #fffdf6;
  border: 2px solid #2c2418;
  border-radius: 10px;
  box-shadow: 0 10px 34px rgba(0, 0, 0, 0.32);
}
.detail-title {
  font-size: 16px;
  font-weight: 700;
  color: #7a1f1f;
  margin-bottom: 8px;
}
.detail-body {
  font-size: 13px;
  line-height: 1.75;
  color: #333;
  text-align: justify;
  word-break: break-word;
}
.detail-actions {
  margin-top: 12px;
  text-align: right;
}
</style>
