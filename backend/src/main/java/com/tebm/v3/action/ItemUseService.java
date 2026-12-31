package com.tebm.v3.action;

import com.tebm.v3.action.ActionDtos.ItemOption;
import com.tebm.v3.action.ActionDtos.UseItemRequest;
import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.cue.Cue;
import com.tebm.v3.cue.Cues;
import com.tebm.v3.item.InventoryEntry;
import com.tebm.v3.item.Item;
import com.tebm.v3.item.Packing;
import com.tebm.v3.power.Power;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** Usar um item que se gasta: no combate custa a ação, como o livro manda para poções. */
@Service
public class ItemUseService {

    private static final double REACH_M = 1.5;

    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final Attacks attacks;
    private final ChronicleService chronicle;
    private final Cues cues;

    ItemUseService(SceneRepository scenes, TokenRepository tokens, Attacks attacks, ChronicleService chronicle, Cues cues) {
        this.scenes = scenes;
        this.tokens = tokens;
        this.attacks = attacks;
        this.chronicle = chronicle;
        this.cues = cues;
    }

    static List<ItemOption> options(Token token, PlayerCharacter character, TurnBudget budget) {
        return character == null ? List.of() : character.getSheet().inventory().stream().filter(e -> e.item().consumable())
                .map(e -> new ItemOption(e.key(), e.item(), e.quantity(), refusal(token, budget))).toList();
    }

    private static String refusal(Token token, TurnBudget budget) {
        String incapacity = AttackRules.incapacity(token);
        return incapacity != null ? incapacity : budget.refusal(Power.Cost.ACTION);
    }

    @Transactional
    public void use(UUID sceneId, UUID tokenId, UseItemRequest r) {
        Scene scene = scenes.require(sceneId);
        Token user = tokens.require(sceneId, tokenId);
        Token target = r.targetId() == null ? user : tokens.require(sceneId, r.targetId());
        PlayerCharacter owner = attacks.characterOf(user);
        InventoryEntry entry = owner == null ? null : owner.getSheet().inventory().stream().filter(e -> e.key().equals(r.key())).findFirst()
                .orElse(null);
        if (entry == null || !entry.item().consumable()) {
            throw new NotFoundException("Este item não está na mochila de " + user.getName() + ".");
        }
        TurnBudget budget = new TurnBudget(scene, user, owner);
        String refusal = refusal(user, budget);
        if (refusal != null) {
            throw new RuleViolationException(refusal + ".");
        }
        if (target != user && AttackRules.distance(scene, user, target) > REACH_M + 0.001) {
            throw new RuleViolationException(target.getName() + " está longe demais para receber o item.");
        }
        Item item = entry.item();
        if (item.heals() && target.isDead()) {
            throw new RuleViolationException(target.getName() + " está morto: a cura não faz efeito.");
        }
        if (item.healDice() != null && r.amount() == null) {
            throw new RuleViolationException("Informe a soma de " + item.healDice() + ".");
        }
        int healed = !item.heals() ? 0 : (item.healDice() == null ? 0 : r.amount()) + item.healBonus();
        String text = user.getName() + " usou " + item.name() + (target == user ? "." : " em " + target.getName() + ".");
        if (healed > 0) {
            text += " " + target.getName() + " recuperou " + Math.min(healed, target.getMaxHitPoints() - target.getHitPoints()) + " PV.";
        }
        chronicle.recordItem(scene, text, owner, entry, Stream.of(user, target).distinct().toList());
        budget.spend(Power.Cost.ACTION);
        owner.carry(Packing.without(owner.getSheet().inventory(), entry.key(), 1), owner.getSheet().coins());
        if (healed > 0) {
            target.heal(healed);
        }
        cues.play(sceneId, Cue.of(Cue.Kind.POWER, user.getId(), null, healed > 0, null,
                List.of(new Cue.Target(target.getId(), healed > 0 ? Cue.Outcome.HEALED : Cue.Outcome.AFFECTED))));
    }
}
